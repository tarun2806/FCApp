package com.farmers2customers.user.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.user.dto.AddressInput;
import com.farmers2customers.user.dto.AddressResponse;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.repository.AddressRepository;

@Service
@Transactional
public class AddressService {

    private final AddressRepository addressRepository;

    public AddressService(AddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listForUser(Long userId) {
        return addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId)
                .stream().map(AddressResponse::from).toList();
    }

    public AddressResponse create(Long userId, AddressInput in) {
        Address a = Address.create(userId);
        apply(a, in);
        boolean first = addressRepository
                .findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId).isEmpty();
        a.setDefault(first);
        return AddressResponse.from(addressRepository.save(a));
    }

    @Transactional(readOnly = true)
    public AddressResponse get(Long userId, Long id) {
        return AddressResponse.from(owned(userId, id));
    }

    public AddressResponse update(Long userId, Long id, AddressInput in) {
        Address a = owned(userId, id);
        apply(a, in);
        return AddressResponse.from(addressRepository.save(a));
    }

    public void delete(Long userId, Long id) {
        Address a = owned(userId, id);
        a.setDeletedAt(java.time.Instant.now());
        a.setDefault(false);
        addressRepository.save(a);
    }

    public AddressResponse setDefault(Long userId, Long id) {
        Address a = owned(userId, id);
        addressRepository.clearDefault(userId);
        a.setDefault(true);
        return AddressResponse.from(addressRepository.save(a));
    }

    /** Internal lookup for serviceability — still ownership-scoped. */
    @Transactional(readOnly = true)
    public Address requireOwned(Long userId, Long id) {
        return owned(userId, id);
    }

    private Address owned(Long userId, Long id) {
        return addressRepository.findByIdAndUserIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Address not found"));
    }

    private void apply(Address a, AddressInput in) {
        a.setLabel(in.label());
        a.setContactName(in.contactName());
        a.setContactPhone(in.contactPhone());
        a.setLine1(in.line1());
        a.setLine2(in.line2());
        a.setLandmark(in.landmark());
        a.setArea(in.area());
        a.setCity(in.city());
        a.setState(in.state());
        if (in.pincode() != null && !in.pincode().isBlank()
                && !in.pincode().trim().matches("\\d{6}")) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Pincode must be a 6-digit Indian PIN code");
        }
        a.setPincode(in.pincode());
        a.setLatitude(in.latitude());
        a.setLongitude(in.longitude());
    }
}
