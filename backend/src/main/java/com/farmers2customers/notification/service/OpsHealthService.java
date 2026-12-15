package com.farmers2customers.notification.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.auth.repository.OtpSendAttemptRepository;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.repository.DeviceTokenRepository;
import com.farmers2customers.notification.repository.NotificationRepository;

/**
 * Platform-health sweeps (CRM-40 OTP provider monitoring, CRM-44 push
 * delivery health). Both raise deduped {@link OpsAlert}s — review-only,
 * operators acknowledge/resolve via the admin ops-alerts API.
 */
@Service
public class OpsHealthService {

    private static final Logger log = LoggerFactory.getLogger(OpsHealthService.class);

    private final OtpSendAttemptRepository otpAttemptRepository;
    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final OpsAlertService opsAlertService;

    private final int otpWindowMinutes;
    private final int otpMinAttempts;
    private final double otpFailureRatio;
    private final int pushWindowHours;
    private final int pushMinNotifications;
    private final double pushFailureRatio;

    public OpsHealthService(OtpSendAttemptRepository otpAttemptRepository,
                            NotificationRepository notificationRepository,
                            DeviceTokenRepository deviceTokenRepository,
                            OpsAlertService opsAlertService,
                            @Value("${f2c.ops.otp.window-minutes:30}") int otpWindowMinutes,
                            @Value("${f2c.ops.otp.min-attempts:5}") int otpMinAttempts,
                            @Value("${f2c.ops.otp.failure-ratio:0.5}") double otpFailureRatio,
                            @Value("${f2c.ops.push.window-hours:24}") int pushWindowHours,
                            @Value("${f2c.ops.push.min-notifications:20}") int pushMinNotifications,
                            @Value("${f2c.ops.push.failure-ratio:0.3}") double pushFailureRatio) {
        this.otpAttemptRepository = otpAttemptRepository;
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.opsAlertService = opsAlertService;
        this.otpWindowMinutes = otpWindowMinutes;
        this.otpMinAttempts = otpMinAttempts;
        this.otpFailureRatio = otpFailureRatio;
        this.pushWindowHours = pushWindowHours;
        this.pushMinNotifications = pushMinNotifications;
        this.pushFailureRatio = pushFailureRatio;
    }

    /**
     * CRM-40: OTP send failure ratio over the trailing window. Dedupe key is
     * bucketed per window so a sustained outage re-alerts each window while a
     * single flap alerts once.
     */
    @Transactional
    public boolean sweepOtpSendHealth() {
        Instant from = Instant.now().minus(otpWindowMinutes, ChronoUnit.MINUTES);
        long total = otpAttemptRepository.countSince(from);
        if (total < otpMinAttempts) {
            return false;
        }
        long failures = otpAttemptRepository.countFailuresSince(from);
        double ratio = (double) failures / total;
        if (ratio <= otpFailureRatio) {
            return false;
        }
        StringBuilder channels = new StringBuilder();
        for (Object[] row : otpAttemptRepository.failuresByChannelSince(from)) {
            if (channels.length() > 0) channels.append(", ");
            channels.append(row[0]).append(": ").append(row[2]).append('/').append(row[1]);
        }
        String bucket = Instant.now().truncatedTo(ChronoUnit.HOURS).toString();
        boolean raised = opsAlertService.raise(OpsAlert.KIND_OTP_SEND_DEGRADED,
                "otp-send-degraded-" + bucket,
                "OTP send failure ratio " + String.format("%.0f", ratio * 100)
                        + "% over last " + otpWindowMinutes + "min (" + failures + "/" + total
                        + " failed). Failures by channel [channel: failures/total]: "
                        + channels);
        if (raised) {
            log.warn("OTP send degradation alert raised: {}% failures in {}min window",
                    String.format("%.0f", ratio * 100), otpWindowMinutes);
        }
        return raised;
    }

    /**
     * CRM-44: push delivery health — FAILED notification ratio plus dead-token
     * hygiene stats over the trailing window.
     */
    @Transactional
    public boolean sweepPushHealth() {
        Instant from = Instant.now().minus(pushWindowHours, ChronoUnit.HOURS);
        long sent = 0;
        long failed = 0;
        for (Object[] row : notificationRepository.statusCountsSince(from)) {
            if ("SENT".equals(row[0])) sent = ((Number) row[1]).longValue();
            if ("FAILED".equals(row[0])) failed = ((Number) row[1]).longValue();
        }
        List<Object[]> tokenHealth = deviceTokenRepository.healthCounts();
        long tokens = tokenHealth.isEmpty() ? 0 : ((Number) tokenHealth.get(0)[0]).longValue();
        long failingTokens = tokenHealth.isEmpty() ? 0
                : ((Number) tokenHealth.get(0)[2]).longValue();

        boolean degraded = false;
        StringBuilder detail = new StringBuilder();
        long total = sent + failed;
        if (total >= pushMinNotifications) {
            double ratio = (double) failed / total;
            if (ratio > pushFailureRatio) {
                degraded = true;
                detail.append("notification failure ratio ")
                        .append(String.format("%.0f", ratio * 100))
                        .append("% over last ").append(pushWindowHours)
                        .append("h (").append(failed).append('/').append(total).append(")");
            }
        }
        if (tokens > 0 && (double) failingTokens / tokens > pushFailureRatio) {
            degraded = true;
            if (detail.length() > 0) detail.append("; ");
            detail.append("device tokens with consecutive failures: ")
                    .append(failingTokens).append('/').append(tokens);
        }
        if (!degraded) {
            return false;
        }
        String bucket = Instant.now().truncatedTo(ChronoUnit.DAYS).toString();
        boolean raised = opsAlertService.raise(OpsAlert.KIND_PUSH_DELIVERY_DEGRADED,
                "push-degraded-" + bucket, detail.toString());
        if (raised) {
            log.warn("Push delivery degradation alert raised: {}", detail);
        }
        return raised;
    }
}
