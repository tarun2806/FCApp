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
import com.farmers2customers.store.dto.HoursConfigDto;
import com.farmers2customers.store.dto.HoursUpdateRequest;
import com.farmers2customers.store.dto.StaffInput;
import com.farmers2customers.store.dto.StoreAdminDto;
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

    public StoreManagementService(StoreRepository storeRepository, StoreUserRepository storeUserRepository,
                                  StoreServiceAreaRepository serviceAreaRepository,
                                  StoreOperatingHoursRepository hoursRepository,
                                  StoreHolidayRepository holidayRepository,
                                  DeliverySlotRepository slotRepository,
                                  StoreSettingRepository settingRepository,
                                  UserRepository userRepository, RoleRepository roleRepository,
                                  PasswordEncoder passwordEncoder) {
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
        if (lat != null && lng != null && s.getLatitude() != null && s.getLongitude() != null) {
            distance = BigDecimal.valueOf(haversineKm(lat, lng, s.getLatitude(), s.getLongitude()));
        }
        return new StorePublicDto(s.getId(), s.getCode(), s.getName(), s.getArea(), s.getCity(),
                distance, s.getStatus() == Store.Status.ACTIVE ? openNow(s.getId()) : null,
                s.getStatus().name(), s.isAcceptsOrders(), s.getOfflineUntil());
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
        apply(s, in);
        Store saved = storeRepository.save(s);
        serviceAreaRepository.findByStoreId(id).stream().findFirst().ifPresent(a -> {
            a.setRadiusKm(in.deliveryRadiusKm());
            a.setPincode(in.pincode());
            a.setLatitude(in.latitude());
            a.setLongitude(in.longitude());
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
        }
        return toAdmin(storeRepository.save(s), staffUserIds(id));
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
        s.setLatitude(in.latitude());
        s.setLongitude(in.longitude());
        s.setPhone(in.phone());
    }

    private Store requireStore(Long id) {
        return storeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
    }

    private StoreAdminDto toAdmin(Store s, List<Long> staffIds) {
        return new StoreAdminDto(s.getId(), s.getCode(), s.getName(), s.getStatus().name(),
                s.getAddressLine1(), s.getAddressLine2(), s.getArea(), s.getCity(), s.getState(),
                s.getPincode(), s.getLatitude(), s.getLongitude(), s.getPhone(), s.isAcceptsOrders(),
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
                        s.getEndTime().toString(), s.isActive()))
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

    public Page<User> listStaff(Pageable pageable) {
        return userRepository.findAll(pageable);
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
        return saved;
    }

    // ---------- helpers ----------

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
