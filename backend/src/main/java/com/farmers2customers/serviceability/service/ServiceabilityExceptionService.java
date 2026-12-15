package com.farmers2customers.serviceability.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.service.OpsAlertService;
import com.farmers2customers.notification.service.StoreStaffNotifier;
import com.farmers2customers.serviceability.entity.ServiceabilityException;
import com.farmers2customers.serviceability.repository.ServiceabilityExceptionRepository;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.repository.AddressRepository;

/**
 * ORD-08 serviceability exception triage. Customers (or the checkout
 * serviceability gate) record a disputed address; ops works the OPEN queue
 * and records RESOLVED/DECLINED with a note. One OPEN row per
 * (user, address, store) — repeat reports return the existing case.
 */
@Service
public class ServiceabilityExceptionService {

    private final ServiceabilityExceptionRepository repository;
    private final AddressRepository addressRepository;
    private final OpsAlertService opsAlertService;
    private final StoreStaffNotifier storeStaffNotifier;

    public ServiceabilityExceptionService(ServiceabilityExceptionRepository repository,
                                          AddressRepository addressRepository,
                                          OpsAlertService opsAlertService,
                                          StoreStaffNotifier storeStaffNotifier) {
        this.repository = repository;
        this.addressRepository = addressRepository;
        this.opsAlertService = opsAlertService;
        this.storeStaffNotifier = storeStaffNotifier;
    }

    /**
     * Records (or returns the existing OPEN) exception for an address that
     * was rejected as unserviceable. Called by checkout on the
     * serviceability failure path and by the customer self-service endpoint.
     */
    @Transactional
    public ServiceabilityException record(Long userId, Long addressId, Long storeId) {
        Address address = addressRepository.findByIdAndUserIdAndDeletedAtIsNull(addressId, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Address not found"));
        var existing = repository.findByUserIdAndAddressIdAndStoreIdAndStatus(
                userId, addressId, storeId, ServiceabilityException.OPEN);
        if (existing.isPresent()) {
            return existing.get();
        }
        ServiceabilityException ex = repository.save(
                ServiceabilityException.of(userId, addressId, storeId, address.getPincode()));
        opsAlertService.raise(OpsAlert.KIND_SERVICEABILITY_EXCEPTION,
                "svc-ex-" + ex.getId(),
                "Serviceability exception #" + ex.getId() + " — user " + userId
                        + ", address " + addressId + ", pincode " + address.getPincode()
                        + (storeId == null ? "" : ", store " + storeId));
        if (storeId != null) {
            storeStaffNotifier.notifyStoreStaff(storeId, "SERVICEABILITY_EXCEPTION",
                    "Serviceability exception",
                    "Address " + addressId + " (pincode " + address.getPincode()
                            + ") was rejected as unserviceable — ops review queued.",
                    "{\"exceptionId\":" + ex.getId() + ",\"addressId\":" + addressId + "}");
        }
        return ex;
    }

    @Transactional(readOnly = true)
    public List<ServiceabilityException> list(String status) {
        if (status != null && !status.isBlank()) {
            return repository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase());
        }
        return repository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public ServiceabilityException resolve(Long id, Long userId, String note) {
        ServiceabilityException ex = owned(id);
        ex.resolve(userId, note);
        return repository.save(ex);
    }

    @Transactional
    public ServiceabilityException decline(Long id, Long userId, String note) {
        ServiceabilityException ex = owned(id);
        ex.decline(userId, note);
        return repository.save(ex);
    }

    private ServiceabilityException owned(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Exception not found"));
    }
}
