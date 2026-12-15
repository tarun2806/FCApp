package com.farmers2customers.store.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.notification.service.StoreStaffNotifier;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreOperatingHour;
import com.farmers2customers.store.repository.StoreHolidayRepository;
import com.farmers2customers.store.repository.StoreOperatingHoursRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;

/**
 * DEL-21/DEL-22 — scheduled outlet opening/closing.
 *
 * <p>Outlets opt in per-store with the {@code auto_schedule=true} store
 * setting. The sweep derives the desired accepts-orders state from the
 * outlet's operating hours and holidays (same Asia/Kolkata rules as
 * {@link StoreManagementService#openNow}) and flips {@code acceptsOrders}
 * at the boundaries:</p>
 *
 * <ul>
 *   <li>Opening: clears offline metadata, marks {@code operating_source =
 *   SCHEDULE}, audits STORE_STATUS_CHANGED and alerts outlet staff.</li>
 *   <li>Closing: sets a schedule reason + expected reopening (next open
 *   instant), alerts outlet staff (DEL-22 proactive offline alert).</li>
 * </ul>
 *
 * <p>Manual staff overrides ({@code operating_source = MANUAL}) are honoured
 * for the current operating period: the sweep skips the outlet until the
 * next schedule boundary (open or close instant) has passed, after which
 * schedule control resumes automatically. Stores without configured hours
 * ({@code openNow == null}) are never touched — the schedule never
 * fabricates an open/closed state.</p>
 */
@Service
public class OutletScheduleService {

    private static final Logger log = LoggerFactory.getLogger(OutletScheduleService.class);

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    static final String AUTO_SCHEDULE_KEY = "auto_schedule";
    static final String SOURCE_MANUAL = "MANUAL";
    static final String SOURCE_SCHEDULE = "SCHEDULE";
    private static final String SCHEDULE_OFFLINE_REASON = "Outside scheduled operating hours";
    private static final int NEXT_OPEN_HORIZON_DAYS = 8;

    private final StoreRepository storeRepository;
    private final StoreOperatingHoursRepository hoursRepository;
    private final StoreHolidayRepository holidayRepository;
    private final StoreSettingRepository settingRepository;
    private final StoreManagementService storeManagementService;
    private final StoreStaffNotifier staffNotifier;
    private final AuditService auditService;

    public OutletScheduleService(StoreRepository storeRepository,
                                 StoreOperatingHoursRepository hoursRepository,
                                 StoreHolidayRepository holidayRepository,
                                 StoreSettingRepository settingRepository,
                                 StoreManagementService storeManagementService,
                                 StoreStaffNotifier staffNotifier,
                                 AuditService auditService) {
        this.storeRepository = storeRepository;
        this.hoursRepository = hoursRepository;
        this.holidayRepository = holidayRepository;
        this.settingRepository = settingRepository;
        this.storeManagementService = storeManagementService;
        this.staffNotifier = staffNotifier;
        this.auditService = auditService;
    }

    /** Sweep entry point (scheduled, named-lock guarded). Returns transitions applied. */
    @Transactional
    public int sweepOperatingSchedule() {
        int changed = 0;
        for (Store s : storeRepository.findAll()) {
            try {
                if (applySchedule(s)) {
                    changed++;
                }
            } catch (Exception e) {
                log.warn("Operating-schedule sweep failed for store {}: {}", s.getId(), e.toString());
            }
        }
        if (changed > 0) {
            log.info("Operating-schedule sweep applied {} transition(s)", changed);
        }
        return changed;
    }

    private boolean applySchedule(Store store) {
        if (store.getStatus() != Store.Status.ACTIVE || !autoScheduleEnabled(store.getId())) {
            return false;
        }
        Boolean open = storeManagementService.openNow(store.getId());
        if (open == null) {
            return false; // hours not configured — never fabricate
        }
        Instant now = Instant.now();
        if (manualOverrideActive(store, now)) {
            return false;
        }
        if (open == store.isAcceptsOrders()) {
            return false;
        }
        boolean before = store.isAcceptsOrders();
        store.setAcceptsOrders(open);
        store.setOperatingSource(SOURCE_SCHEDULE);
        store.setOperatingChangedBy(null);
        store.setOperatingChangedAt(now);
        if (open) {
            store.setOfflineReason(null);
            store.setOfflineUntil(null);
        } else {
            store.setOfflineReason(SCHEDULE_OFFLINE_REASON);
            store.setOfflineUntil(nextOpenInstant(store.getId(), now));
        }
        storeRepository.save(store);
        auditService.recordChange(null, "SYSTEM", "STORE_STATUS_CHANGED", "store",
                String.valueOf(store.getId()), store.getId(),
                java.util.Map.of("acceptsOrders", before),
                java.util.Map.of("acceptsOrders", open, "source", SOURCE_SCHEDULE),
                "{\"scheduled\":true}");
        staffNotifier.notifyStoreStaff(store.getId(), open ? "STORE_OPEN" : "STORE_SCHEDULE_CLOSED",
                open ? "Outlet reopened per schedule" : "Outlet closed per schedule",
                open ? "Outlet " + store.getName() + " is now accepting orders."
                        : "Outlet " + store.getName() + " closed for scheduled off-hours.",
                "{\"storeId\":" + store.getId()
                        + ",\"operatingStatus\":\"" + (open ? "ONLINE" : "OFFLINE") + "\"}");
        return true;
    }

    /**
     * A MANUAL override only holds for the current operating period: once the
     * most recent schedule boundary (today's/yesterday's open or close
     * instant) is newer than the manual change, schedule control resumes.
     */
    private boolean manualOverrideActive(Store store, Instant now) {
        if (!SOURCE_MANUAL.equals(store.getOperatingSource())
                || store.getOperatingChangedAt() == null) {
            return false;
        }
        Instant lastBoundary = lastScheduleBoundary(store.getId(), now);
        return store.getOperatingChangedAt().isAfter(lastBoundary);
    }

    /** Most recent open/close boundary instant at or before {@code now}. */
    private Instant lastScheduleBoundary(Long storeId, Instant now) {
        ZonedDateTime nowIst = now.atZone(KOLKATA);
        Instant best = nowIst.toLocalDate().atStartOfDay(KOLKATA).toInstant();
        for (int i = 0; i < 2; i++) {
            LocalDate d = nowIst.toLocalDate().minusDays(i);
            for (Instant boundary : dayBoundaries(storeId, d)) {
                if (!boundary.isAfter(now) && boundary.isAfter(best)) {
                    best = boundary;
                }
            }
        }
        return best;
    }

    /** Open and close instants for one outlet-local date (empty when closed/holiday). */
    private List<Instant> dayBoundaries(Long storeId, LocalDate date) {
        List<Instant> out = new ArrayList<>();
        if (holidayRepository.existsByStoreIdAndHolidayDate(storeId, date)) {
            return out;
        }
        int dow = date.getDayOfWeek().getValue() % 7;
        for (StoreOperatingHour h : hoursRepository.findByStoreId(storeId)) {
            if (h.getDayOfWeek() != dow || h.isClosed()) {
                continue;
            }
            ZonedDateTime open = date.atTime(h.getOpenTime()).atZone(KOLKATA);
            out.add(open.toInstant());
            LocalTime close = h.getCloseTime();
            ZonedDateTime closeAt = close.isAfter(h.getOpenTime()) || close.equals(h.getOpenTime())
                    ? date.atTime(close).atZone(KOLKATA)
                    : date.plusDays(1).atTime(close).atZone(KOLKATA);
            out.add(closeAt.toInstant());
        }
        return out;
    }

    /** Next instant the outlet is scheduled to open, scanning up to 8 days ahead. */
    private Instant nextOpenInstant(Long storeId, Instant now) {
        ZonedDateTime cursor = now.atZone(KOLKATA);
        for (int i = 0; i < NEXT_OPEN_HORIZON_DAYS; i++) {
            LocalDate d = cursor.toLocalDate().plusDays(i);
            if (holidayRepository.existsByStoreIdAndHolidayDate(storeId, d)) {
                continue;
            }
            int dow = d.getDayOfWeek().getValue() % 7;
            for (StoreOperatingHour h : hoursRepository.findByStoreId(storeId)) {
                if (h.getDayOfWeek() == dow && !h.isClosed()) {
                    Instant open = d.atTime(h.getOpenTime()).atZone(KOLKATA).toInstant();
                    if (open.isAfter(now)) {
                        return open;
                    }
                }
            }
        }
        return null;
    }

    private boolean autoScheduleEnabled(Long storeId) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, AUTO_SCHEDULE_KEY)
                .map(s -> "true".equalsIgnoreCase(s.getSettingValue().trim()))
                .orElse(false);
    }
}
