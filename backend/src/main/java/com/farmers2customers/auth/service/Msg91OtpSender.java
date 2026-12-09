package com.farmers2customers.auth.service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * MSG91 Flow API adapter for transactional OTP SMS (Indian DLT route).
 * Active only when {@code f2c.sms.provider=msg91} AND the staging/prod
 * profile is running — dev/test keeps {@link LoggingOtpSender}.
 *
 * Required configuration (never committed):
 *   F2C_SMS_PROVIDER=msg91
 *   F2C_MSG91_AUTH_KEY=<MSG91 dashboard auth key>
 *   F2C_SMS_SENDER_ID=<6-char DLT sender id>
 *   F2C_SMS_DLT_TEMPLATE_ID=<DLT-approved template id with ##OTP## variable>
 *
 * The OTP is sent as the template's variable value; the code itself is never
 * logged. Delivery failures surface as 502 so the client can retry/resend.
 */
@Component
@Profile({"staging", "prod"})
@ConditionalOnProperty(name = "f2c.sms.provider", havingValue = "msg91")
public class Msg91OtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(Msg91OtpSender.class);
    private static final String DEFAULT_BASE_URL = "https://control.msg91.com";

    private final RestClient http;
    private final String senderId;
    private final String templateId;
    private final String otpVariable;

    public Msg91OtpSender(
            @Value("${f2c.sms.msg91.auth-key:}") String authKey,
            @Value("${f2c.sms.sender-id:}") String senderId,
            @Value("${f2c.sms.dlt-template-id:}") String templateId,
            @Value("${f2c.sms.msg91.base-url:" + DEFAULT_BASE_URL + "}") String baseUrl,
            @Value("${f2c.sms.msg91.otp-variable:OTP}") String otpVariable) {
        if (authKey == null || authKey.isBlank() || senderId == null || senderId.isBlank()
                || templateId == null || templateId.isBlank()) {
            throw new IllegalStateException(
                    "f2c.sms.provider=msg91 requires auth-key, sender-id and dlt-template-id");
        }
        this.http = buildClient(baseUrl, authKey);
        this.senderId = senderId;
        this.templateId = templateId;
        this.otpVariable = otpVariable;
    }

    /** Test hook: inject a pre-built client (e.g. bound to MockRestServiceServer). */
    Msg91OtpSender(RestClient http, String senderId, String templateId, String otpVariable) {
        this.http = http;
        this.senderId = senderId;
        this.templateId = templateId;
        this.otpVariable = otpVariable;
    }

    private static RestClient buildClient(String baseUrl, String authKey) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(3));
        rf.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().baseUrl(baseUrl)
                .requestFactory(rf)
                .defaultHeader("authkey", authKey)
                .defaultHeader("accept", "application/json")
                .build();
    }

    @Override
    public void sendOtp(String destination, String code) {
        // destination is +91XXXXXXXXXX (validated upstream); MSG91 wants digits only.
        String mobile = destination.replaceFirst("^\\+", "");
        Map<String, Object> body = Map.of(
                "template_id", templateId,
                "sender", senderId,
                "short_url", "0",
                "recipients", List.of(Map.of("mobiles", mobile, otpVariable, code)));
        try {
            http.post()
                    .uri("/api/v5/flow/")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            // Provider/transport failure — do not leak the code or provider
            // payload into logs; surface a retryable upstream error.
            log.warn("MSG91 OTP send failed for destination={}: {}", destination, e.getMessage());
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY,
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "Could not send the verification code. Please try again.");
        }
    }
}
