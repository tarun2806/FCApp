package com.farmers2customers.serviceability.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.serviceability.dto.StoreDiscoveryRequest;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse.Location;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse.Outlet;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreServiceArea;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreServiceAreaRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.service.AddressService;

/**
 * Automatic outlet discovery. A store is eligible only when it is ACTIVE,
 * accepts orders, has coordinates, and the customer location is within its
 * configured service radius (or matches a configured service-area pincode).
 * Outlets explicitly closed at the current time are excluded; outlets with
 * unconfigured hours report openNow=null rather than a fabricated value.
 * Ranking: distance, then configured delivery fee. Fee/ETA are null when the
 * business has not configured them — never invented.
 */
@Service
@Transactional(readOnly = true)
public class StoreDiscoveryService {

    private final StoreRepository storeRepository;
    private final StoreServiceAreaRepository serviceAreaRepository;
    private final StoreSettingRepository settingRepository;
    private final StoreManagementService storeManagementService;
    private final AddressService addressService;

    public StoreDiscoveryService(StoreRepository storeRepository,
                                 StoreServiceAreaRepository serviceAreaRepository,
                                 StoreSettingRepository settingRepository,
                                 StoreManagementService storeManagementService,
                                 AddressService addressService) {
        this.storeRepository = storeRepository;
        this.serviceAreaRepository = serviceAreaRepository;
        this.settingRepository = settingRepository;
        this.storeManagementService = storeManagementService;
        this.addressService = addressService;
    }

    public StoreDiscoveryResponse discover(StoreDiscoveryRequest req, Long userId) {
        ResolvedLocation loc = resolve(req, userId);
        if (loc == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Exactly one location source is required: latitude+longitude, addressId, or pincode");
        }

        List<Outlet> outlets = new ArrayList<>();
        List<StoreDiscoveryResponse.UnavailableOutlet> unavailable = new ArrayList<>();
        for (Store s : storeRepository.findAllByOrderByNameAsc()) {
            if (s.getStatus() != Store.Status.ACTIVE || !s.isAcceptsOrders()) {
                unavailable.add(new StoreDiscoveryResponse.UnavailableOutlet(s.getId(), s.getCode(),
                        s.getName(), s.getArea(),
                        s.getStatus() != Store.Status.ACTIVE
                                ? "Outlet is " + s.getStatus().name().toLowerCase()
                                : "Outlet is not accepting orders"));
                continue;
            }
            Boolean openNow = storeManagementService.openNow(s.getId());
            if (Boolean.FALSE.equals(openNow)) {
                unavailable.add(new StoreDiscoveryResponse.UnavailableOutlet(s.getId(), s.getCode(),
                        s.getName(), s.getArea(), "Outlet is currently closed"));
                continue; // explicitly closed now — not eligible
            }
            BigDecimal distance = null;
            BigDecimal radius = radiusFor(s.getId());
            boolean coordMatch = false;
            if (loc.lat != null && loc.lng != null && s.getLatitude() != null && s.getLongitude() != null) {
                distance = BigDecimal.valueOf(StoreManagementService.haversineKm(
                        loc.lat, loc.lng, s.getLatitude(), s.getLongitude()));
                coordMatch = radius != null
                        ? distance.compareTo(radius) <= 0
                        : true; // no radius configured: coordinate match only
            }
            // Pincode service areas are a fallback/exception path: consulted
            // whenever coordinates did not already qualify the outlet.
            boolean pincodeMatched = false;
            if (!coordMatch && loc.pincode != null) {
                pincodeMatched = serviceAreaRepository.findByStoreIdAndActiveTrue(s.getId()).stream()
                        .anyMatch(a -> a.getPincode() != null && loc.pincode.equals(a.getPincode().trim()));
            }
            if (!coordMatch && !pincodeMatched) {
                continue;
            }

            List<String> reasons = new ArrayList<>();
            if (coordMatch && distance != null) {
                reasons.add("Within delivery radius (" + distance.setScale(1, java.math.RoundingMode.HALF_UP) + " km)");
            }
            if (pincodeMatched) {
                reasons.add("Service area covers pincode " + loc.pincode);
            }
            if (openNow == null) {
                reasons.add("Operating hours not configured");
            }
            BigDecimal fee = settingDecimal(s.getId(), "delivery_fee");
            Integer eta = settingInt(s.getId(), "eta_minutes");
            outlets.add(new Outlet(s.getId(), s.getCode(), s.getName(), s.getArea(), distance, eta, fee,
                    openNow, 0, false, reasons));
        }

        outlets.sort(Comparator
                .comparing((Outlet o) -> o.distanceKm() == null ? BigDecimal.valueOf(Double.MAX_VALUE) : o.distanceKm())
                .thenComparing(o -> o.deliveryFee() == null ? BigDecimal.valueOf(Double.MAX_VALUE) : o.deliveryFee()));
        List<Outlet> ranked = new ArrayList<>();
        for (int i = 0; i < outlets.size(); i++) {
            Outlet o = outlets.get(i);
            ranked.add(new Outlet(o.storeId(), o.code(), o.name(), o.area(), o.distanceKm(), o.etaMinutes(),
                    o.deliveryFee(), o.openNow(), i + 1, i == 0, o.reasons()));
        }

        return new StoreDiscoveryResponse(!ranked.isEmpty(),
                new Location(loc.lat, loc.lng, loc.resolvedAddress), ranked,
                ranked.isEmpty() ? null : ranked.get(0).storeId(), List.copyOf(unavailable));
    }

    /** Coordinate-form alias for GET /serviceability. */
    public StoreDiscoveryResponse discoverByCoords(BigDecimal lat, BigDecimal lng) {
        return discover(new StoreDiscoveryRequest(lat, lng, null, null, null), null);
    }

    /** Saved-address discovery — caller must own the address. */
    public StoreDiscoveryResponse discoverForAddress(Long userId, Long addressId) {
        return discover(new StoreDiscoveryRequest(null, null, addressId, null, null), userId);
    }

    private record ResolvedLocation(BigDecimal lat, BigDecimal lng, String pincode, String resolvedAddress) {
        ResolvedLocation(BigDecimal lat, BigDecimal lng, String pincode) {
            this(lat, lng, pincode, null);
        }
    }

    private ResolvedLocation resolve(StoreDiscoveryRequest req, Long userId) {
        int sources = 0;
        if (req.latitude() != null || req.longitude() != null) sources++;
        if (req.addressId() != null) sources++;
        if (req.pincode() != null && !req.pincode().isBlank()) sources++;
        if (sources != 1) {
            return null;
        }
        if (req.latitude() != null || req.longitude() != null) {
            if (req.latitude() == null || req.longitude() == null) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "latitude and longitude required together");
            }
            return new ResolvedLocation(req.latitude(), req.longitude(), null);
        }
        if (req.addressId() != null) {
            if (userId == null) {
                throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Authentication required");
            }
            Address a = addressService.requireOwned(userId, req.addressId());
            String pin = a.getPincode() == null ? null : a.getPincode().trim();
            if (a.getLatitude() != null && a.getLongitude() != null) {
                return new ResolvedLocation(a.getLatitude(), a.getLongitude(), pin,
                        String.join(", ", java.util.stream.Stream.of(a.getLine1(), a.getLine2(), a.getArea(),
                                a.getCity(), a.getState(), a.getPincode()).filter(x -> x != null && !x.isBlank())
                                .toList()));
            }
            return new ResolvedLocation(null, null, pin);
        }
        return new ResolvedLocation(null, null, req.pincode().trim());
    }

    private BigDecimal radiusFor(Long storeId) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, "delivery_radius_km")
                .map(s -> parseDecimal(s.getSettingValue()))
                .or(() -> serviceAreaRepository.findByStoreIdAndActiveTrue(storeId).stream()
                        .map(StoreServiceArea::getRadiusKm).filter(java.util.Objects::nonNull).findFirst())
                .orElse(null);
    }

    private BigDecimal settingDecimal(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .map(s -> parseDecimal(s.getSettingValue())).orElse(null);
    }

    private Integer settingInt(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .map(s -> {
                    try { return Integer.valueOf(s.getSettingValue().trim()); }
                    catch (NumberFormatException e) { return null; }
                }).orElse(null);
    }

    private BigDecimal parseDecimal(String v) {
        try { return new BigDecimal(v.trim()); } catch (Exception e) { return null; }
    }
}
