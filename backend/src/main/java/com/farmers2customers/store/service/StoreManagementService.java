package com.farmers2customers.store.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.service.StoreStaffNotifier;
import com.farmers2customers.store.dto.HoursConfigDto;
import com.farmers2customers.store.dto.HoursUpdateRequest;
import com.farmers2customers.store.dto.StaffInput;
import com.farmers2customers.store.dto.StoreAdminDto;
import com.farmers2customers.store.dto.StoreConfigDto;
import com.farmers2customers.store.dto.StoreInput;
import com.farmers2customers.store.dto.StorePublicDto;
import com.farmers2customers.store.entity.DeliverySlot;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreHoliday;
import com.farmers2customers.store.entity.StoreOperatingHour;
import com.farmers2customers.store.entity.StoreServiceArea;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.DeliverySlotRepository;
import com.farmers2customers.store.repository.StoreHolidayRepository;
import com.farmers2customers.store.repository.StoreOperatingHoursRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreServiceAreaRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.entity.Role;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.entity.UserStatus;
import com.farmers2customers.user.entity.UserType;
import com.farmers2customers.user.repository.RoleRepository;
import com.farmers2customers.user.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class StoreManagementService {

    private final StoreRepository storeRepository;
    private final StoreUserRepository storeUserRepository;
    private final StoreServiceAreaRepository serviceAreaRepository;
    private final StoreOperatingHoursRepository hoursRepository;
    private final StoreHolidayRepository holidayRepository;
    private final DeliverySlotRepository slotRepository;
    private final StoreSettingRepository settingRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OutletScopeService outletScopeService;
    private final StoreStaffNotifier staffNotifier;

    public StoreManagementService(StoreRepository storeRepository, StoreUserRepository storeUserRepository,
                                  StoreServiceAreaRepository serviceAreaRepository,
                                  StoreOperatingHoursRepository hoursRepository,
                                  StoreHolidayRepository holidayRepository,
                                  DeliverySlotRepository slotRepository,
                                  StoreSettingRepository settingRepository,
                                  UserRepository userRepository, RoleRepository roleRepository,
                                  PasswordEncoder passwordEncoder, OutletScopeService outletScopeService,
                                  StoreStaffNotifier staffNotifier) {
        this.storeRepository = storeRepository;
        this.storeUserRepository = storeUserRepository;
        this.serviceAreaRepository = serviceAreaRepository;
        this.hoursRepository = hoursRepository;
        this.holidayRepository = holidayRepository;
        this.slotRepository = slotRepository;
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.outletScopeService = outletScopeService;
        this.staffNotifier = staffNotifier;
    }

    // ---------- public reads ----------

    public List<StorePublicDto> listPublic(BigDecimal lat, BigDecimal lng) {
        return storeRepository.findAllByOrderByNameAsc().stream()
                .filter(s -> s.getStatus() == Store.Status.ACTIVE)
                .map(s -> toPublic(s, lat, lng))
                .toList();
    }

    public StorePublicDto getPublic(Long id, BigDecimal lat, BigDecimal lng) {
        Store s = storeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
        return toPublic(s, lat, lng);
    }

    private StorePublicDto toPublic(Store s, BigDecimal lat, BigDecimal lng) {
        BigDecimal distance = null;
        // Only confirmed physical coordinates feed customer-facing distances;
        // provisional search/geocoded values are never trusted downstream.
        if (lat != null && lng != null && s.isLocationConfirmed()
                && s.getLatitude() != null && s.getLongitude() != null) {
            distance = BigDecimal.valueOf(haversineKm(lat, lng, s.getLatitude(), s.getLongitude()));
        }
        return new StorePublicDto(s.getId(), s.getCode(), s.getName(), s.getArea(), s.getCity(),
                distance, s.getStatus() == Store.Status.ACTIVE ? openNow(s.getId()) : null,
                s.getStatus().name(), s.isAcceptsOrders(), s.getOfflineUntil());
    }

    /**
     * Public commerce config for the storefront cart drawer: delivery fee and
     * free-delivery threshold. Store-scoped setting wins; the global
     * (store_id NULL) row is the fallback, matching getSettings() semantics.
     */
    public StoreConfigDto publicConfig(Long storeId) {
        Store s = storeRepository.findById(storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
        return new StoreConfigDto(s.getId(),
                publicSettingDecimal(storeId, "delivery_fee"),
                publicSettingDecimal(storeId, "free_delivery_threshold"));
    }

    private BigDecimal publicSettingDecimal(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .or(() -> settingRepository.findByStoreIdIsNullAndSettingKey(key))
                .map(StoreSetting::getSettingValue)
                .map(v -> {
                    try { return new BigDecimal(v.trim()); }
                    catch (Exception e) { return null; }
                })
                .orElse(null);
    }

    // ---------- admin: stores ----------

    public List<StoreAdminDto> listForStaff(List<Long> visibleStoreIds, boolean allOutlets) {
        List<Store> stores = allOutlets
                ? storeRepository.findAllByOrderByNameAsc()
                : storeRepository.findAllById(visibleStoreIds);
        Map<Long, List<Long>> staff = staffMap();
        return stores.stream().map(s -> toAdmin(s, staff.getOrDefault(s.getId(), List.of()))).toList();
    }

    @Transactional
    public StoreAdminDto create(StoreInput in) {
        if (storeRepository.existsByCode(in.code())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Store code already exists");
        }
        Store s = Store.create(in.code(), in.name(), in.city());
        apply(s, in);
        Store saved = storeRepository.save(s);
        StoreServiceArea area = new StoreServiceArea();
        area.setStoreId(saved.getId());
        area.setName(in.area());
        area.setPincode(in.pincode());
        area.setLatitude(in.latitude());
        area.setLongitude(in.longitude());
        area.setRadiusKm(in.deliveryRadiusKm());
        serviceAreaRepository.save(area);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", in.deliveryRadiusKm().toPlainString()));
        return toAdmin(saved, List.of());
    }

    @Transactional
    public StoreAdminDto update(Long id, StoreInput in) {
        Store s = requireStore(id);
        if (!in.code().equals(s.getCode()) && storeRepository.existsByCode(in.code())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Store code already exists");
        }
        apply(s, in);
        Store saved = storeRepository.save(s);
        serviceAreaRepository.findByStoreId(id).stream().findFirst().ifPresent(a -> {
            a.setRadiusKm(in.deliveryRadiusKm());
            a.setPincode(in.pincode());
            // The service-area anchor mirrors the store's effective coords;
            // a confirmed location is only moved via confirmLocation, which
            // syncs the anchor itself.
            if (!saved.isLocationConfirmed() && in.latitude() != null && in.longitude() != null) {
                a.setLatitude(in.latitude());
                a.setLongitude(in.longitude());
            }
            serviceAreaRepository.save(a);
        });
        upsertSetting(id, "delivery_radius_km", in.deliveryRadiusKm().toPlainString());
        return toAdmin(saved, staffUserIds(id));
    }

    @Transactional
    public StoreAdminDto setStatus(Long id, String status, Boolean acceptingOrders) {
        return setStatus(id, status, acceptingOrders, null, null, null);
    }

    /**
     * Lifecycle + operating-status update. ONLINE requires lifecycle ACTIVE —
     * an outlet can never accept orders while DRAFT/PAUSED/CLOSED/INACTIVE.
     * Offline metadata (reason, expected reopening) is cleared when the outlet
     * goes back online or its lifecycle leaves ACTIVE.
     */
    @Transactional
    public StoreAdminDto setStatus(Long id, String status, Boolean acceptingOrders,
                                   String offlineReason, Instant offlineUntil, Long actorId) {
        Store s = requireStore(id);
        Store.Status newLifecycle = s.getStatus();
        if (status != null) {
            try {
                newLifecycle = Store.Status.valueOf(status);
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Invalid status: " + status);
            }
        }
        boolean newAccepts = acceptingOrders != null ? acceptingOrders : s.isAcceptsOrders();
        // ONLINE requires lifecycle ACTIVE — but only reject an explicit
        // online request; a lifecycle change alone keeps the stored
        // acceptsOrders flag so reactivation restores the prior state.
        if (Boolean.TRUE.equals(acceptingOrders) && newLifecycle != Store.Status.ACTIVE) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Outlet must be ACTIVE to accept orders — current lifecycle: " + newLifecycle);
        }
        if (offlineUntil != null && offlineUntil.isBefore(Instant.now())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Expected reopening time must be in the future");
        }
        boolean wasAccepting = s.isAcceptsOrders();
        s.setStatus(newLifecycle);
        s.setAcceptsOrders(newAccepts);
        if (newAccepts || newLifecycle != Store.Status.ACTIVE) {
            s.setOfflineReason(null);
            s.setOfflineUntil(null);
        } else {
            s.setOfflineReason(offlineReason == null || offlineReason.isBlank() ? null : offlineReason.trim());
            s.setOfflineUntil(offlineUntil);
        }
        if (acceptingOrders != null) {
            s.setOperatingChangedBy(actorId);
            s.setOperatingChangedAt(Instant.now());
            // DEL-21: explicit staff toggles are MANUAL overrides — the
            // schedule sweep yields to them until the next schedule boundary.
            s.setOperatingSource("MANUAL");
        }
        Store saved = storeRepository.save(s);
        // DEL-22: proactive offline alert to outlet staff on the
        // accepting-orders true→false transition.
        if (wasAccepting && !newAccepts) {
            notifyStoreOffline(saved);
        }
        return toAdmin(saved, staffUserIds(id));
    }

    public StoreAdminDto getAdmin(Long id, List<Long> visibleStoreIds, boolean allOutlets) {
        Store s = requireStore(id);
        if (!allOutlets && !visibleStoreIds.contains(id)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
        }
        return toAdmin(s, staffUserIds(id));
    }

    private void apply(Store s, StoreInput in) {
        s.setCode(in.code());
        s.setName(in.name());
        s.setAddressLine1(in.addressLine());
        s.setArea(in.area());
        s.setCity(in.city());
        s.setState(in.state());
        s.setPincode(in.pincode());
        applyCoordinates(s, in.latitude(), in.longitude());
        s.setPhone(in.phone());
    }

    /**
     * Coordinates supplied through StoreInput (typed fields, address search,
     * geocoding) are provisional: they never mark the location confirmed.
     * Omitting both leaves the stored coordinates untouched, so unrelated
     * profile edits cannot wipe them. Once a location is manually confirmed
     * it is immutable here — only {@link #confirmLocation} may move it, so
     * stale form values or geocoded results can never overwrite it.
     */
    private void applyCoordinates(Store s, BigDecimal lat, BigDecimal lng) {
        if (lat == null && lng == null || s.isLocationConfirmed()) {
            return;
        }
        validateCoordinates(lat, lng);
        s.setLatitude(lat);
        s.setLongitude(lng);
        s.setLocationConfirmed(false);
        s.setLocationConfirmedAt(null);
        s.setLocationConfirmedBy(null);
    }

    static void validateCoordinates(BigDecimal lat, BigDecimal lng) {
        if (lat == null || lng == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude and longitude must be provided together");
        }
        if (lat.compareTo(BigDecimal.valueOf(-90)) < 0 || lat.compareTo(BigDecimal.valueOf(90)) > 0
                || lng.compareTo(BigDecimal.valueOf(-180)) < 0 || lng.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude must be between -90 and 90 and longitude between -180 and 180");
        }
    }

    /**
     * Manual physical-location confirmation from the map picker. Persists
     * the exact coordinates and marks them confirmed; the service-area
     * anchor follows so radius-based coverage stays centered on the real
     * outlet. Optimistic locking (@Version) rejects concurrent overwrites.
     */
    @Transactional
    public StoreAdminDto confirmLocation(Long id, BigDecimal lat, BigDecimal lng, Long actorId) {
        Store s = requireStore(id);
        validateCoordinates(lat, lng);
        s.setLatitude(lat);
        s.setLongitude(lng);
        s.setLocationConfirmed(true);
        s.setLocationConfirmedAt(Instant.now());
        s.setLocationConfirmedBy(actorId);
        Store saved = storeRepository.save(s);
        serviceAreaRepository.findByStoreId(id).stream().findFirst().ifPresent(a -> {
            a.setLatitude(lat);
            a.setLongitude(lng);
            serviceAreaRepository.save(a);
        });
        return toAdmin(saved, staffUserIds(id));
    }

    private Store requireStore(Long id) {
        return storeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
    }

    private StoreAdminDto toAdmin(Store s, List<Long> staffIds) {
        return new StoreAdminDto(s.getId(), s.getCode(), s.getName(), s.getStatus().name(),
                s.getAddressLine1(), s.getAddressLine2(), s.getArea(), s.getCity(), s.getState(),
                s.getPincode(), s.getLatitude(), s.getLongitude(),
                s.isLocationConfirmed(), s.getLocationConfirmedAt(), s.getLocationConfirmedBy(),
                s.getVersion(), s.getPhone(), s.isAcceptsOrders(),
                s.getOfflineReason(), s.getOfflineUntil(), s.getOperatingChangedAt(),
                s.getOperatingChangedBy(), staffIds, s.getCreatedAt(), s.getUpdatedAt());
    }

    // ---------- admin: hours / holidays / slots / settings ----------

    public HoursConfigDto getHours(Long storeId) {
        if (storeId != null) {
            requireStore(storeId);
        }
        return buildHours(storeId);
    }

    @Transactional
    public HoursConfigDto updateHours(Long storeId, HoursUpdateRequest req) {
        requireStore(storeId);
        if (req.hours() != null) {
            hoursRepository.deleteByStoreId(storeId);
            for (HoursUpdateRequest.HourEntry h : req.hours()) {
                if (h.openTime() == null || h.closeTime() == null) {
                    throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "openTime/closeTime required");
                }
                hoursRepository.save(StoreOperatingHour.of(storeId, h.dayOfWeek(),
                        LocalTime.parse(h.openTime()), LocalTime.parse(h.closeTime()),
                        Boolean.TRUE.equals(h.closed())));
            }
        }
        if (req.holidays() != null) {
            holidayRepository.deleteByStoreId(storeId);
            for (HoursUpdateRequest.HolidayEntry h : req.holidays()) {
                holidayRepository.save(StoreHoliday.of(storeId, LocalDate.parse(h.date()), h.reason()));
            }
        }
        if (req.slots() != null) {
            slotRepository.findByStoreId(storeId).forEach(slotRepository::delete);
            for (HoursUpdateRequest.SlotEntry sl : req.slots()) {
                DeliverySlot d = new DeliverySlot();
                d.setStoreId(storeId);
                d.setSlotName(sl.name());
                d.setStartTime(LocalTime.parse(sl.startTime()));
                d.setEndTime(LocalTime.parse(sl.endTime()));
                d.setActive(sl.active() == null || sl.active());
                if (sl.capacity() != null && sl.capacity() < 0) {
                    throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                            "slot capacity must be >= 0");
                }
                d.setCapacity(sl.capacity());
                slotRepository.save(d);
            }
        }
        return buildHours(storeId);
    }

    private HoursConfigDto buildHours(Long storeId) {
        List<HoursConfigDto.HourEntry> hours = storeId == null ? List.of()
                : hoursRepository.findByStoreId(storeId).stream()
                .map(h -> new HoursConfigDto.HourEntry(h.getDayOfWeek(), h.getOpenTime().toString(),
                        h.getCloseTime().toString(), h.isClosed()))
                .toList();
        List<HoursConfigDto.HolidayEntry> holidays = storeId == null ? List.of()
                : holidayRepository.findByStoreId(storeId).stream()
                .map(h -> new HoursConfigDto.HolidayEntry(h.getHolidayDate().toString(), h.getReason()))
                .toList();
        List<HoursConfigDto.SlotEntry> slots = storeId == null ? List.of()
                : slotRepository.findByStoreId(storeId).stream()
                .map(s -> new HoursConfigDto.SlotEntry(s.getSlotName(), s.getStartTime().toString(),
                        s.getEndTime().toString(), s.isActive(), s.getCapacity()))
                .toList();
        Map<String, String> settings = new HashMap<>();
        settingRepository.findByStoreIdIsNull().forEach(s -> settings.put(s.getSettingKey(), s.getSettingValue()));
        if (storeId != null) {
            settingRepository.findByStoreId(storeId)
                    .forEach(s -> settings.put(s.getSettingKey(), s.getSettingValue()));
        }
        return new HoursConfigDto(hours, holidays, slots, settings);
    }

    /** Open-now check used by discovery and public store reads. Asia/Kolkata. */
    public Boolean openNow(Long storeId) {
        var now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Kolkata"));
        LocalDate today = now.toLocalDate();
        if (holidayRepository.existsByStoreIdAndHolidayDate(storeId, today)) {
            return false;
        }
        List<StoreOperatingHour> hours = hoursRepository.findByStoreId(storeId);
        if (hours.isEmpty()) {
            return null; // hours not configured — unknown, not fabricated
        }
        int dow = today.getDayOfWeek().getValue() % 7; // Mon=1..Sun=7 -> Sun=0
        return hours.stream()
                .filter(h -> h.getDayOfWeek() == dow)
                .findFirst()
                .map(h -> !h.isClosed() && !now.toLocalTime().isBefore(h.getOpenTime())
                        && now.toLocalTime().isBefore(h.getCloseTime()))
                .orElse(false);
    }

    public Map<String, String> getSettings(Long storeId) {
        Map<String, String> out = new HashMap<>();
        if (storeId == null) {
            settingRepository.findByStoreIdIsNull().forEach(s -> out.put(s.getSettingKey(), s.getSettingValue()));
        } else {
            requireStore(storeId);
            settingRepository.findByStoreId(storeId).forEach(s -> out.put(s.getSettingKey(), s.getSettingValue()));
            settingRepository.findByStoreIdIsNull().forEach(s -> out.putIfAbsent(s.getSettingKey(), s.getSettingValue()));
        }
        return out;
    }

    @Transactional
    public Map<String, String> updateSettings(Long storeId, Map<String, String> values) {
        if (storeId != null) {
            requireStore(storeId);
        }
        values.forEach((k, v) -> {
            var existing = storeId == null
                    ? settingRepository.findByStoreIdIsNullAndSettingKey(k)
                    : settingRepository.findByStoreIdAndSettingKey(storeId, k);
            if (existing.isPresent()) {
                existing.get().setSettingValue(String.valueOf(v));
                settingRepository.save(existing.get());
            } else {
                settingRepository.save(StoreSetting.of(storeId, k, String.valueOf(v)));
            }
        });
        return getSettings(storeId);
    }

    private void upsertSetting(Long storeId, String key, String value) {
        settingRepository.findByStoreIdAndSettingKey(storeId, key).ifPresentOrElse(
                s -> { s.setSettingValue(value); settingRepository.save(s); },
                () -> settingRepository.save(StoreSetting.of(storeId, key, value)));
    }

    // ---------- admin: staff ----------

    /**
     * Staff &amp; Permissions listing — strictly user_type = 'STAFF'.
     * Phone-OTP customers (user_type = 'CUSTOMER') must never leak into
     * this list even if they somehow hold staff-looking role rows.
     */
    public Page<User> listStaff(Pageable pageable) {
        return userRepository.findStaffPage(UserType.STAFF, pageable);
    }

    @Transactional
    public com.farmers2customers.user.entity.User createStaff(StaffInput in) {
        return saveStaff(null, in);
    }

    @Transactional
    public com.farmers2customers.user.entity.User updateStaff(Long userId, StaffInput in) {
        return saveStaff(userId, in);
    }

    private com.farmers2customers.user.entity.User saveStaff(Long userId, StaffInput in) {
        User user;
        if (userId == null) {
            if (userRepository.existsByEmailIgnoreCase(in.email())) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "A user with this email already exists");
            }
            if (in.password() == null || in.password().isBlank()) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "password is required");
            }
            user = new User(UserType.STAFF);
            user.setEmail(in.email().trim().toLowerCase());
            user.setPasswordHash(passwordEncoder.encode(in.password()));
        } else {
            user = userRepository.findById(userId)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "User not found"));
            if (!user.getUserType().equals(UserType.STAFF)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Target user is not staff");
            }
        }
        user.setFullName(in.fullName());
        if (in.status() != null) {
            user.setStatus(UserStatus.valueOf(in.status()));
        }
        user.getRoles().clear();
        for (String code : in.roles()) {
            Role role = roleRepository.findByCode(code)
                    .orElseThrow(() -> ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown role: " + code));
            user.addRole(role);
        }
        User saved = userRepository.save(user);
        storeUserRepository.deleteAll(storeUserRepository.findByUserId(saved.getId()));
        boolean first = true;
        for (Long storeId : in.storeIds()) {
            storeUserRepository.save(new StoreUser(storeId, saved.getId(), first));
            first = false;
        }
        // Roles and outlet mappings changed — drop the cached authorization
        // scope so @outletGuard sees the new mapping immediately.
        outletScopeService.evictUser(saved.getId());
        return saved;
    }

    // ---------- helpers ----------

    /**
     * DEL-22: in-app + push alert to every staff member of an outlet that
     * just stopped accepting orders. Failures are logged, never propagated —
     * an alerting problem must not roll back the status change.
     */
    private void notifyStoreOffline(Store store) {
        String reason = store.getOfflineReason() == null || store.getOfflineReason().isBlank()
                ? "manual update" : store.getOfflineReason();
        String body = "Outlet " + store.getName() + " is offline (" + reason + ")."
                + (store.getOfflineUntil() != null
                        ? " Expected reopening: " + store.getOfflineUntil() : "");
        staffNotifier.notifyStoreStaff(store.getId(), "STORE_OFFLINE", "Outlet offline", body,
                "{\"storeId\":" + store.getId() + ",\"operatingStatus\":\"OFFLINE\"}");
    }

    private Map<Long, List<Long>> staffMap() {
        Map<Long, List<Long>> map = new HashMap<>();
        storeUserRepository.findAll().forEach(su ->
                map.computeIfAbsent(su.getUserId(), k -> new java.util.ArrayList<>()).add(su.getStoreId()));
        return map;
    }

    private List<Long> staffUserIds(Long storeId) {
        return storeUserRepository.findByStoreId(storeId).stream().map(StoreUser::getUserId).toList();
    }

    public static double haversineKm(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2.doubleValue() - lat1.doubleValue());
        double dLng = Math.toRadians(lng2.doubleValue() - lng1.doubleValue());
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1.doubleValue())) * Math.cos(Math.toRadians(lat2.doubleValue()))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
