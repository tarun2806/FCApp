package com.farmers2customers.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

/**
 * Unit tests for the n8n webhook consumer: envelope shape, HMAC signature,
 * headers, and failure propagation (non-2xx must throw so the outbox relay
 * applies retry/backoff/dead-letter).
 */
class N8nWebhookOutboxConsumerTest {

    private static final String SECRET = "test-signing-secret-0123456789";
    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    private record Captured(int status, Headers headers, String body) {}

    private HttpServer startServer(List<Captured> captured, AtomicInteger statusToReturn) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/hook", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            captured.add(new Captured(statusToReturn.get(), exchange.getRequestHeaders(), body));
            byte[] resp = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusToReturn.get(), resp.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(resp); }
        });
        s.start();
        return s;
    }

    private OutboxEvent event() {
        OutboxEvent e = OutboxEvent.pending("evt-123", "OrderStatusChangedEvent", "Order", "42",
                "{\"orderId\":42,\"storeId\":7,\"fromStatus\":\"PLACED\",\"toStatus\":\"CONFIRMED\"}",
                Instant.now());
        return e;
    }

    private N8nWebhookOutboxConsumer consumer(String url) {
        return new N8nWebhookOutboxConsumer(url, SECRET, "OrderStatusChangedEvent", 2000, 3000, objectMapper);
    }

    @Test
    void deliversSignedEnvelopeWithIdempotencyHeaders() throws Exception {
        List<Captured> captured = new CopyOnWriteArrayList<>();
        server = startServer(captured, new AtomicInteger(200));
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";

        consumer(url).consume(event());

        assertThat(captured).hasSize(1);
        Captured c = captured.get(0);
        Headers h = c.headers();

        // Idempotency + routing headers
        assertThat(h.getFirst("X-f2c-delivery-id")).isEqualTo("evt-123");
        assertThat(h.getFirst("X-f2c-event-id")).isEqualTo("evt-123");
        assertThat(h.getFirst("X-f2c-event-type")).isEqualTo("OrderStatusChangedEvent");
        assertThat(h.getFirst("X-f2c-schema-version")).isEqualTo("1");
        assertThat(h.getFirst("X-f2c-timestamp")).isNotBlank();
        assertThat(h.getFirst("X-f2c-signature")).startsWith("sha256=");

        // Envelope body shape
        var envelope = objectMapper.readTree(c.body());
        assertThat(envelope.get("deliveryId").asText()).isEqualTo("evt-123");
        assertThat(envelope.get("eventType").asText()).isEqualTo("OrderStatusChangedEvent");
        assertThat(envelope.get("aggregateType").asText()).isEqualTo("Order");
        assertThat(envelope.get("aggregateId").asText()).isEqualTo("42");
        assertThat(envelope.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(envelope.get("payload").get("toStatus").asText()).isEqualTo("CONFIRMED");

        // Signature verifies against canonical scheme: HMAC(secret, ts + "." + body)
        String ts = h.getFirst("X-f2c-timestamp");
        String expected = N8nWebhookOutboxConsumer.sign(ts, c.body().getBytes(StandardCharsets.UTF_8), SECRET);
        assertThat(h.getFirst("X-f2c-signature")).isEqualTo(expected);
    }

    @Test
    void non2xxResponseThrowsForRelayRetry() throws Exception {
        List<Captured> captured = new CopyOnWriteArrayList<>();
        server = startServer(captured, new AtomicInteger(500));
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";

        assertThatThrownBy(() -> consumer(url).consume(event()))
                .hasMessageContaining("500");
        assertThat(captured).hasSize(1);
    }

    @Test
    void unreachableEndpointThrows() {
        // Port 1 is never listening — connection refused must propagate.
        N8nWebhookOutboxConsumer c = consumer("http://127.0.0.1:1/hook");
        assertThatThrownBy(() -> c.consume(event())).isInstanceOf(Exception.class);
    }

    @Test
    void signatureIsDeterministicAndBodySensitive() throws Exception {
        byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        String s1 = N8nWebhookOutboxConsumer.sign("1700000000", body, SECRET);
        String s2 = N8nWebhookOutboxConsumer.sign("1700000000", body, SECRET);
        String s3 = N8nWebhookOutboxConsumer.sign("1700000001", body, SECRET);
        String s4 = N8nWebhookOutboxConsumer.sign("1700000000", "{\"a\":2}".getBytes(), SECRET);
        assertThat(s1).isEqualTo(s2).startsWith("sha256=").hasSize(71);
        assertThat(s3).isNotEqualTo(s1); // timestamp is signed
        assertThat(s4).isNotEqualTo(s1); // body is signed
    }

    @Test
    void constructorRejectsMissingConfig() {
        assertThatThrownBy(() -> new N8nWebhookOutboxConsumer("", SECRET, "T", 1, 1, objectMapper))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new N8nWebhookOutboxConsumer("http://x", "", "T", 1, 1, objectMapper))
                .isInstanceOf(IllegalStateException.class);
    }
}
