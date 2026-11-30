package com.farmers2customers.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/**
 * Amazon SES v2 email transport for staging/prod. Active only when
 * {@code f2c.email.provider=ses}; credentials come from the default AWS
 * credential chain (ECS task role / env), never from config files.
 * The domain identity must be verified in SES with DKIM before use.
 */
@Component
@Profile({"staging", "prod"})
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "f2c.email.provider", havingValue = "ses")
public class SesEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SesEmailSender.class);

    private final SesV2Client client;
    private final String from;
    private final String defaultReplyTo;

    public SesEmailSender(
            @Value("${f2c.email.from:no-reply@farmers2customers.com}") String from,
            @Value("${f2c.email.reply-to:}") String defaultReplyTo,
            @Value("${f2c.email.region:${AWS_REGION:ap-south-1}}") String region) {
        this.client = SesV2Client.builder().region(Region.of(region)).build();
        this.from = from;
        this.defaultReplyTo = defaultReplyTo;
    }

    @Override
    public void send(EmailSender.Message msg) {
        try {
            var sesMessage = software.amazon.awssdk.services.sesv2.model.Message.builder()
                    .subject(Content.builder().data(msg.subject()).build())
                    .body(Body.builder()
                            .text(Content.builder().data(msg.textBody()).build())
                            .build())
                    .build();
            SendEmailRequest.Builder req = SendEmailRequest.builder()
                    .fromEmailAddress(from)
                    .destination(Destination.builder()
                            .toAddresses(msg.to()).build())
                    .content(software.amazon.awssdk.services.sesv2.model.EmailContent.builder()
                            .simple(sesMessage).build());
            String replyTo = msg.replyTo() != null && !msg.replyTo().isBlank()
                    ? msg.replyTo() : defaultReplyTo;
            if (replyTo != null && !replyTo.isBlank()) {
                req.replyToAddresses(replyTo);
            }
            client.sendEmail(req.build());
        } catch (Exception e) {
            // Never log message bodies — they may contain OTP codes.
            log.error("SES send failed to {}: {}", mask(msg.to()), e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "Email delivery is temporarily unavailable");
        }
    }

    private static String mask(String email) {
        if (email == null) return "***";
        int at = email.indexOf('@');
        return at <= 1 ? "***" : email.charAt(0) + "***" + email.substring(at);
    }
}
