package com.farmers2customers.notification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.farmers2customers.common.event.OutboxEvent;
import com.farmers2customers.common.event.OutboxEventRepository;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.entity.OpsHeartbeat;
import com.farmers2customers.notification.repository.OpsHeartbeatRepository;

/**
 * OPS-50 operational monitoring sweep: outbox dead-letters/backlog and
 * external-job heartbeat staleness (backups etc.) -> deduped ops_alerts.
 * Backup verification itself stays external; this alerts when the reported
 * heartbeat stops arriving.
 */
@Service
public class OpsMonitoringService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final OutboxEventRepository outboxRepository;
    private final OpsHeartbeatRepository heartbeatRepository;
    private final OpsAlertService alertService;
    private final long backlogThreshold;
    private final long backlogStaleMinutes;
    private final long heartbeatStaleMinutes;
    private final List<String> expectedHeartbeats;

    public OpsMonitoringService(OutboxEventRepository outboxRepository,
                                OpsHeartbeatRepository heartbeatRepository,
                                OpsAlertService alertService,
                                @Value("${f2c.ops.outbox.backlog-threshold:100}") long backlogThreshold,
                                @Value("${f2c.ops.outbox.stale-minutes:30}") long backlogStaleMinutes,
                                @Value("${f2c.ops.heartbeat.stale-minutes:1560}") long heartbeatStaleMinutes,
                                @Value("${f2c.ops.heartbeats.expected:db-backup}") String expectedHeartbeats) {
        this.outboxRepository = outboxRepository;
        this.heartbeatRepository = heartbeatRepository;
        this.alertService = alertService;
        this.backlogThreshold = backlogThreshold;
        this.backlogStaleMinutes = backlogStaleMinutes;
        this.heartbeatStaleMinutes = heartbeatStaleMinutes;
        this.expectedHeartbeats = Arrays.stream(expectedHeartbeats.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /** Raises deduped alerts for outbox failures/backlog and stale heartbeats. */
    public void sweep() {
        sweepOutbox();
        sweepHeartbeats();
    }

    private void sweepOutbox() {
        long dead = outboxRepository.countByStatus(OutboxEvent.DEAD);
        if (dead > 0) {
            alertService.raise(OpsAlert.KIND_OUTBOX_DEAD_LETTERED,
                    "outbox-dead-" + dayKey(),
                    dead + " outbox event(s) dead-lettered — inspect event_outbox DEAD rows");
        }
        long open = outboxRepository.countByStatusIn(List.of(OutboxEvent.PENDING, OutboxEvent.FAILED));
        var oldest = outboxRepository.oldestOpenCreatedAt();
        boolean stale = oldest.map(t -> t.isBefore(Instant.now().minusSeconds(backlogStaleMinutes * 60)))
                .orElse(false);
        if (open > backlogThreshold || stale) {
            alertService.raise(OpsAlert.KIND_OUTBOX_BACKLOG,
                    "outbox-backlog-" + hourKey(),
                    "outbox backlog: " + open + " open event(s), oldest open age "
                            + oldest.map(t -> java.time.Duration.between(t, Instant.now()).toMinutes() + "min")
                                    .orElse("n/a"));
        }
    }

    private void sweepHeartbeats() {
        Instant cutoff = Instant.now().minusSeconds(heartbeatStaleMinutes * 60);
        for (String name : expectedHeartbeats) {
            OpsHeartbeat h = heartbeatRepository.findByName(name).orElse(null);
            boolean missing = h == null || h.getLastSuccessAt() == null;
            boolean staleBeat = !missing && h.getLastSuccessAt().isBefore(cutoff);
            if (missing || staleBeat) {
                alertService.raise(OpsAlert.KIND_HEARTBEAT_STALE,
                        "heartbeat-stale-" + name + "-" + dayKey(),
                        "Expected heartbeat '" + name + "' " + (missing ? "never reported" : "last success "
                                + h.getLastSuccessAt() + " (stale > " + heartbeatStaleMinutes + "min)")
                                + " — check the external job (backup/monitoring script)");
            }
        }
    }

    /** Records a successful external-job run; called by the admin heartbeat endpoint. */
    public OpsHeartbeat report(String name, String detail) {
        OpsHeartbeat h = heartbeatRepository.findByName(name).orElseGet(() -> OpsHeartbeat.of(name, detail));
        h.reportSuccess(detail);
        return heartbeatRepository.save(h);
    }

    private String dayKey() {
        return LocalDate.now(IST).format(DAY);
    }

    private String hourKey() {
        return LocalDate.now(IST).format(DAY) + "-" + java.time.LocalTime.now(IST).getHour();
    }
}
