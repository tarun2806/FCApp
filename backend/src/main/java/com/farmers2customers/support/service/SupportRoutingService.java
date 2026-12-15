package com.farmers2customers.support.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * OPS-45: category/priority auto-routing for new tickets. Time- or
 * money-sensitive categories escalate to HIGH; everything else stays
 * NORMAL. The ticket is then assigned to the SUPPORT_STAFF/SUPER_ADMIN user
 * with the fewest open tickets (deterministic lowest-userId tiebreak) so the
 * queue self-balances without n8n involvement.
 */
@Service
public class SupportRoutingService {

    /** Category → default priority. Unmapped categories stay NORMAL. */
    private static final Map<String, String> PRIORITY_BY_CATEGORY = Map.of(
            "PAYMENT", "HIGH",
            "REFUND", "HIGH",
            "DELIVERY_DELAY", "HIGH");

    private static final Set<String> ROUTABLE_ROLES = Set.of("SUPPORT_STAFF", "SUPER_ADMIN");
    private static final List<String> NON_TERMINAL =
            List.of("OPEN", "IN_PROGRESS", "WAITING_FOR_CUSTOMER");

    private final SupportTicketRepository ticketRepository;
    private final UserRepository userRepository;

    public SupportRoutingService(SupportTicketRepository ticketRepository,
                                 UserRepository userRepository) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
    }

    /**
     * Applies category priority and least-loaded auto-assignment. Returns a
     * human-readable routing note for the status history, or null when
     * nothing changed.
     */
    @Transactional
    public String route(SupportTicket ticket) {
        String mapped = PRIORITY_BY_CATEGORY.getOrDefault(ticket.getCategory(), "NORMAL");
        if (!mapped.equals(ticket.getPriority())) {
            ticket.setPriority(mapped);
        }
        Long assignee = leastLoadedSupportUser();
        StringBuilder note = new StringBuilder();
        if (!"NORMAL".equals(mapped)) {
            note.append("auto-priority ").append(mapped);
        }
        if (assignee != null && ticket.getAssignedTo() == null) {
            ticket.setAssignedTo(assignee);
            if (note.length() > 0) note.append(", ");
            note.append("auto-assigned to user ").append(assignee);
        }
        return note.length() == 0 ? null : note.toString();
    }

    private Long leastLoadedSupportUser() {
        List<User> staff = userRepository.findByRoles_CodeIn(ROUTABLE_ROLES);
        return staff.stream()
                .min(Comparator
                        .comparingLong((User u) -> ticketRepository
                                .countByAssignedToAndStatusIn(u.getId(), NON_TERMINAL))
                        .thenComparingLong(User::getId))
                .map(User::getId)
                .orElse(null);
    }
}
