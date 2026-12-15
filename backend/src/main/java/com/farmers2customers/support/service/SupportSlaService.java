package com.farmers2customers.support.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.notification.service.OpsAlertService;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.repository.SupportTicketMessageRepository;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * OPS-46: support response/resolution SLA sweep. Non-terminal tickets that
 * exceed the first-response or resolution SLA raise deduped ops alerts and
 * notify the support staff pool — exactly once per ticket per breach kind.
 */
@Service
public class SupportSlaService {

    private static final Logger log = LoggerFactory.getLogger(SupportSlaService.class);

    private static final List<String> NON_TERMINAL =
            List.of("OPEN", "IN_PROGRESS", "WAITING_FOR_CUSTOMER");
    private static final Set<String> STAFF_ROLES = Set.of("SUPPORT_STAFF", "SUPER_ADMIN");

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final OpsAlertService opsAlertService;
    private final NotificationService notificationService;

    private final long firstResponseSlaMinutes;
    private final long resolutionSlaHours;

    public SupportSlaService(SupportTicketRepository ticketRepository,
                             SupportTicketMessageRepository messageRepository,
                             UserRepository userRepository,
                             OpsAlertService opsAlertService,
                             NotificationService notificationService,
                             @Value("${f2c.support.first-response-sla-minutes:240}") long firstResponseSlaMinutes,
                             @Value("${f2c.support.resolution-sla-hours:72}") long resolutionSlaHours) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.opsAlertService = opsAlertService;
        this.notificationService = notificationService;
        this.firstResponseSlaMinutes = firstResponseSlaMinutes;
        this.resolutionSlaHours = resolutionSlaHours;
    }

    @Transactional
    public int sweepSupportSla() {
        int raised = 0;
        raised += sweepFirstResponse();
        raised += sweepResolution();
        return raised;
    }

    private int sweepFirstResponse() {
        Instant cutoff = Instant.now().minus(firstResponseSlaMinutes, ChronoUnit.MINUTES);
        int raised = 0;
        for (SupportTicket t : ticketRepository
                .findTop200ByStatusInAndFirstStaffReplyAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
                        NON_TERMINAL, cutoff)) {
            // Legacy tickets may have replies but no stamp — check messages too.
            if (messageRepository.existsByTicketIdAndStaffTrueAndKind(t.getId(), "MESSAGE")) {
                continue;
            }
            String dedupe = "support-fr-" + t.getId();
            boolean isNew = opsAlertService.raise(OpsAlert.KIND_SUPPORT_FIRST_RESPONSE_BREACHED,
                    dedupe, "Ticket " + t.getTicketNumber() + " (" + t.getCategory() + ", "
                            + t.getPriority() + ") has had no staff reply for >"
                            + firstResponseSlaMinutes + "min");
            if (isNew) {
                raised++;
                notifySupportPool("SUPPORT_SLA_BREACH",
                        "Support SLA breach — " + t.getTicketNumber(),
                        "No staff reply within " + firstResponseSlaMinutes
                                + "min: " + t.getSubject(),
                        "{\"ticketId\":" + t.getId() + "}");
            }
        }
        return raised;
    }

    private int sweepResolution() {
        Instant cutoff = Instant.now().minus(resolutionSlaHours, ChronoUnit.HOURS);
        int raised = 0;
        for (SupportTicket t : ticketRepository
                .findTop200ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(NON_TERMINAL, cutoff)) {
            String dedupe = "support-res-" + t.getId();
            boolean isNew = opsAlertService.raise(OpsAlert.KIND_SUPPORT_RESOLUTION_BREACHED,
                    dedupe, "Ticket " + t.getTicketNumber() + " (" + t.getCategory() + ") still "
                            + t.getStatus() + " after >" + resolutionSlaHours + "h");
            if (isNew) {
                raised++;
                notifySupportPool("SUPPORT_SLA_BREACH",
                        "Resolution SLA breach — " + t.getTicketNumber(),
                        "Open >" + resolutionSlaHours + "h: " + t.getSubject(),
                        "{\"ticketId\":" + t.getId() + "}");
            }
        }
        return raised;
    }

    private void notifySupportPool(String type, String title, String body, String dataJson) {
        for (User u : userRepository.findByRoles_CodeIn(STAFF_ROLES)) {
            try {
                notificationService.notifyUser(u.getId(), type, title, body, dataJson);
            } catch (Exception e) {
                log.warn("SLA notification failed for user {}: {}", u.getId(), e.getMessage());
            }
        }
    }
}
