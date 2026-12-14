package com.farmers2customers.common.event;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Delivers committed outbox events to the configured n8n webhook as a signed
 * {@link AutomationEnvelope}. Runs inside the outbox relay — outside any DB
 * transaction — so external latency never holds locks; failures propagate to
 * the relay's retry/backoff/dead-letter machinery unchanged.
 *
 * <p>Security: every request carries {@code X-F2C-Signature} =
 * {@code sha256=HMAC_SHA256(secret, timestamp + "." + rawBody)} plus
 * {@code X-F2C-Timestamp}; receivers must reject stale timestamps and dedupe
 * on {@code X-F2C-Delivery-Id}. The signing secret comes from
 * {@code F2C_N8N_SIGNING_SECRET} and is never logged.</p>
 *
 * <p>Active only when {@code f2c.n8n.enabled=true}, a webhook URL and a
 * signing secret are configured, and the event type is listed in
 * {@code f2c.n8n.event-types}. n8n receives events only — it never writes to
 * the F2C database; any state change must go through authenticated backend
 * APIs.</p>
 */
@Component
@ConditionalOnProperty(name = "f2c.n8n.enabled", havingValue = "true")
public class N8nWebhookOutboxConsumer implements OutboxConsumer {

    private static final Logger log = LoggerFactory.getLogger(N8nWebhookOutboxConsumer.class);

    public static final String HEADER_DELIVERY_ID = "X-F2C-Delivery-Id";
    public static final String HEADER_EVENT_ID = "X-F2C-Event-Id";
    public static final String HEADER_EVENT_TYPE = "X-F2C-Event-Type";
    public static final String HEADER_TIMESTAMP = "X-F2C-Timestamp";
    public static final String HEADER_SIGNATURE = "X-F2C-Signature";
    public static final String HEADER_SCHEMA_VERSION = "X-F2C-Schema-Version";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String webhookUrl;
    private final String signingSecret;
    private final Set<String> eventTypes;

    public N8nWebhookOutboxConsumer(
            @Value("${f2c.n8n.webhook-url:}") String webhookUrl,
            @Value("${f2c.n8n.signing-secret:}") String signingSecret,
            @Value("${f2c.n8n.event-types:OrderStatusChangedEvent}") String eventTypes,
            @Value("${f2c.n8n.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${f2c.n8n.read-timeout-ms:10000}") int readTimeoutMs,
            ObjectMapper objectMapper) {
        if (webhookUrl == null || webhookUrl.isBlank() || signingSecret == null || signingSecret.isBlank()) {
            throw new IllegalStateException(
                    "f2c.n8n.enabled=true requires f2c.n8n.webhook-url and f2c.n8n.signing-secret");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.webhookUrl = webhookUrl;
        this.signingSecret = signingSecret;
        this.eventTypes = Arrays.stream(eventTypes.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        if (this.eventTypes.isEmpty()) {
            throw new IllegalStateException("f2c.n8n.event-types must list at least one event type");
        }
    }

    @Override
    public Set<String> eventTypes() {
        return eventTypes;
    }

    @Override
    public void consume(OutboxEvent event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayload());
        AutomationEnvelope envelope = AutomationEnvelope.from(event, payload);
        byte[] body = objectMapper.writeValueAsBytes(envelope);
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String signature = sign(timestamp, body, signingSecret);

        restClient.post()
                .uri(webhookUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HEADER_DELIVERY_ID, envelope.deliveryId())
                .header(HEADER_EVENT_ID, envelope.eventId())
                .header(HEADER_EVENT_TYPE, envelope.eventType())
                .header(HEADER_TIMESTAMP, timestamp)
                .header(HEADER_SIGNATURE, signature)
                .header(HEADER_SCHEMA_VERSION, String.valueOf(AutomationEnvelope.SCHEMA_VERSION))
                .body(body)
                .retrieve()
                .toBodilessEntity();
        // Any non-2xx throws RestClientResponseException → relay retry/backoff.
        // Log only routing metadata — never the payload (may contain PII).
        log.debug("Delivered outbox event {} ({}) to n8n", event.getId(), event.getEventType());
    }

    /**
     * {@code sha256=<hex>} over {@code timestamp + "." + rawBody} — the
     * canonical scheme receivers must implement for verification.
     */
    public static String sign(String timestamp, byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] message = new byte[timestamp.getBytes(StandardCharsets.UTF_8).length + 1 + body.length];
        byte[] ts = timestamp.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(ts, 0, message, 0, ts.length);
        message[ts.length] = '.';
        System.arraycopy(body, 0, message, ts.length + 1, body.length);
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(message));
    }
}
