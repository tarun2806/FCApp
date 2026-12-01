package com.farmers2customers.store.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.store.dto.ServiceAreaInput;
import com.farmers2customers.store.dto.ServiceAreaResponse;
import com.farmers2customers.store.entity.StoreServiceArea;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreServiceAreaRepository;

/**
 * Outlet service-area management. Rows in store_service_areas drive
 * pincode-based outlet discovery; this service is the only admin-facing
 * write path besides the derived row created with the outlet profile.
 * Pincodes are unique per outlet regardless of active state.
 */
@Service
@Transactional(readOnly = true)
public class ServiceAreaService {

    private final StoreServiceAreaRepository repository;
    private final StoreRepository storeRepository;

    public ServiceAreaService(StoreServiceAreaRepository repository, StoreRepository storeRepository) {
        this.repository = repository;
        this.storeRepository = storeRepository;
    }

    public List<ServiceAreaResponse> list(Long storeId, Boolean active, String pincode, String q) {
        requireStore(storeId);
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        String pin = normalizePincode(pincode);
        return repository.findByStoreId(storeId).stream()
                .filter(a -> active == null || a.isActive() == active)
                .filter(a -> pin == null || pin.equals(a.getPincode()))
                .filter(a -> needle == null || (a.getName() != null
                        && a.getName().toLowerCase(Locale.ROOT).contains(needle)))
                .map(ServiceAreaService::toResponse)
                .toList();
    }

    @Transactional
    public ServiceAreaResponse create(Long storeId, ServiceAreaInput in) {
        requireStore(storeId);
        validateCoverage(in);
        StoreServiceArea area = new StoreServiceArea();
        area.setStoreId(storeId);
        checkDuplicate(storeId, normalizePincode(in.pincode()), null);
        apply(area, in);
        return toResponse(repository.save(area));
    }

    @Transactional
    public ServiceAreaResponse update(Long storeId, Long areaId, ServiceAreaInput in) {
        requireStore(storeId);
        validateCoverage(in);
        StoreServiceArea area = requireArea(storeId, areaId);
        checkDuplicate(storeId, normalizePincode(in.pincode()), areaId);
        apply(area, in);
        return toResponse(repository.save(area));
    }

    @Transactional
    public ServiceAreaResponse setStatus(Long storeId, Long areaId, boolean active) {
        requireStore(storeId);
        StoreServiceArea area = requireArea(storeId, areaId);
        area.setActive(active);
        return toResponse(repository.save(area));
    }

    @Transactional
    public void delete(Long storeId, Long areaId) {
        requireStore(storeId);
        repository.delete(requireArea(storeId, areaId));
    }

    private void apply(StoreServiceArea area, ServiceAreaInput in) {
        area.setName(blankToNull(in.name()));
        area.setPincode(normalizePincode(in.pincode()));
        area.setLatitude(in.latitude());
        area.setLongitude(in.longitude());
        area.setRadiusKm(in.radiusKm());
        if (in.active() != null) {
            area.setActive(in.active());
        }
    }

    private void validateCoverage(ServiceAreaInput in) {
        boolean hasPincode = in.pincode() != null && !in.pincode().isBlank();
        boolean hasCoords = in.latitude() != null && in.longitude() != null;
        if (!hasPincode && !hasCoords) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "A service area requires a pincode or a latitude+longitude pair");
        }
        if ((in.latitude() == null) != (in.longitude() == null)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude and longitude must be provided together");
        }
        if (hasPincode && !normalizePincode(in.pincode()).matches("\\d{6}")) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Pincode must be a 6-digit Indian PIN code");
        }
    }

    private void checkDuplicate(Long storeId, String pincode, Long excludeId) {
        if (pincode == null) {
            return;
        }
        boolean dup = repository.findByStoreIdAndPincode(storeId, pincode).stream()
                .anyMatch(a -> !Objects.equals(a.getId(), excludeId));
        if (dup) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "A service area with pincode " + pincode + " already exists for this outlet");
        }
    }

    private StoreServiceArea requireArea(Long storeId, Long areaId) {
        return repository.findByIdAndStoreId(areaId, storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Service area not found"));
    }

    private void requireStore(Long storeId) {
        if (!storeRepository.existsById(storeId)) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found");
        }
    }

    static String normalizePincode(String pincode) {
        if (pincode == null) {
            return null;
        }
        String trimmed = pincode.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static ServiceAreaResponse toResponse(StoreServiceArea a) {
        return new ServiceAreaResponse(a.getId(), a.getStoreId(), a.getName(), a.getPincode(),
                a.getLatitude(), a.getLongitude(), a.getRadiusKm(), a.isActive(),
                a.getCreatedAt(), a.getUpdatedAt());
    }
}
