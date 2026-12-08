package com.farmers2customers.user.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.user.dto.AddressDedupeReport;
import com.farmers2customers.user.dto.AddressInput;
import com.farmers2customers.user.dto.AddressResponse;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.repository.AddressRepository;
import com.farmers2customers.user.repository.UserRepository;

@Service
@Transactional
public class AddressService {

    /** ~250 m — coordinates only veto a text match when they are clearly different places. */
    private static final double COORD_TOLERANCE_KM = 0.25;
    /** ~50 m — tight radius for the coordinate-assisted match on near-identical text. */
    private static final double COORD_MATCH_KM = 0.05;

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final AuditService auditService;

    public AddressService(AddressRepository addressRepository, UserRepository userRepository,
                          CartRepository cartRepository, AuditService auditService) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listForUser(Long userId) {
        return addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId)
                .stream().map(AddressResponse::from).toList();
    }

    public AddressResponse create(Long userId, AddressInput in) {
        validatePincode(in);
        // Serialize address writes per user so concurrent submissions cannot
        // both pass the duplicate check and insert two rows.
        userRepository.findByIdForUpdate(userId);
        Address dup = findDuplicate(userId, in, null);
        if (dup != null) {
            return AddressResponse.from(dup, true);
        }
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
        validatePincode(in);
        Address a = owned(userId, id);
        if (findDuplicate(userId, in, id) != null) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "An identical address already exists — edit that address instead");
        }
        apply(a, in);
        return AddressResponse.from(addressRepository.save(a));
    }

    public void delete(Long userId, Long id) {
        Address a = owned(userId, id);
        a.setDeletedAt(Instant.now());
        a.setDefault(false);
        addressRepository.save(a);
        // Orders keep their own address_snapshot — carts just lose the hint.
        cartRepository.reassignAddress(id, null);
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

    /**
     * Auditable dedupe pass over one customer's saved addresses. Groups are
     * formed with the same rules as create-time detection; the keeper is the
     * default address if present, otherwise the oldest. Dry-run reports only.
     */
    public AddressDedupeReport dedupeForUser(Long userId, boolean dryRun, Long actorId) {
        userRepository.findByIdForUpdate(userId);
        List<Address> all = addressRepository
                .findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId);

        List<List<Address>> groups = new ArrayList<>();
        List<Address> remaining = new ArrayList<>(all);
        while (!remaining.isEmpty()) {
            Address seed = remaining.remove(0);
            List<Address> group = new ArrayList<>();
            group.add(seed);
            remaining.removeIf(a -> { if (sameAddress(seed, a)) { group.add(a); return true; } return false; });
            if (group.size() > 1) groups.add(group);
        }

        int removed = 0, carts = 0;
        List<AddressDedupeReport.Group> report = new ArrayList<>();
        for (List<Address> g : groups) {
            Address keeper = g.get(0); // sorted: default first, then oldest
            List<Long> removedIds = new ArrayList<>();
            List<String> removedSummaries = new ArrayList<>();
            int cartRefs = 0;
            for (int i = 1; i < g.size(); i++) {
                Address loser = g.get(i);
                removedIds.add(loser.getId());
                removedSummaries.add(summarize(loser));
                if (dryRun) {
                    cartRefs += cartRepository.countByAddressId(loser.getId());
                } else {
                    cartRefs += cartRepository.reassignAddress(loser.getId(), keeper.getId());
                    loser.setDeletedAt(Instant.now());
                    loser.setDefault(false);
                    addressRepository.save(loser);
                }
            }
            removed += removedIds.size();
            carts += cartRefs;
            report.add(new AddressDedupeReport.Group(keeper.getId(), summarize(keeper),
                    removedIds, removedSummaries, cartRefs));
        }
        if (!dryRun && !groups.isEmpty()) {
            auditService.record(new AuditService.AuditEntry(actorId, "USER", "ADDRESS_DEDUPE",
                    "user", String.valueOf(userId), null, null, null,
                    "{\"groups\":" + groups.size() + ",\"removed\":" + removed + "}"));
        }
        return new AddressDedupeReport(dryRun, userId, all.size(), groups.size(),
                dryRun ? removed : removed, carts, report);
    }

    private Address owned(Long userId, Long id) {
        return addressRepository.findByIdAndUserIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Address not found"));
    }

    // ---- duplicate detection -------------------------------------------------

    private Address findDuplicate(Long userId, AddressInput in, Long excludeId) {
        if (digits(in.pincode()).isEmpty()) return null;
        for (Address a : addressRepository
                .findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId)) {
            if (excludeId != null && excludeId.equals(a.getId())) continue;
            if (sameAddress(a, in)) return a;
        }
        return null;
    }

    private boolean sameAddress(Address a, AddressInput in) {
        if (!digits(a.getPincode()).equals(digits(in.pincode()))) return false;
        if (textKey(a.getLine1(), a.getLine2(), a.getLandmark(), a.getArea(), a.getCity(), a.getState())
                .equals(textKey(in.line1(), in.line2(), in.landmark(), in.area(), in.city(), in.state()))) {
            return coordsCompatible(a.getLatitude(), a.getLongitude(), in.latitude(), in.longitude());
        }
        // Coordinate-assisted match: identical street + area within ~50 m is the
        // same premises even if landmark/city/state were typed differently.
        return norm(a.getLine1()).equals(norm(in.line1()))
                && norm(a.getLine2()).equals(norm(in.line2()))
                && norm(a.getArea()).equals(norm(in.area()))
                && distanceKm(a.getLatitude(), a.getLongitude(), in.latitude(), in.longitude()) <= COORD_MATCH_KM;
    }

    private boolean sameAddress(Address a, Address b) {
        if (!digits(a.getPincode()).equals(digits(b.getPincode()))) return false;
        if (textKey(a.getLine1(), a.getLine2(), a.getLandmark(), a.getArea(), a.getCity(), a.getState())
                .equals(textKey(b.getLine1(), b.getLine2(), b.getLandmark(), b.getArea(), b.getCity(), b.getState()))) {
            return coordsCompatible(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
        }
        return norm(a.getLine1()).equals(norm(b.getLine1()))
                && norm(a.getLine2()).equals(norm(b.getLine2()))
                && norm(a.getArea()).equals(norm(b.getArea()))
                && distanceKm(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()) <= COORD_MATCH_KM;
    }

    /** Text match stands unless both sides have coordinates that are clearly elsewhere. */
    private boolean coordsCompatible(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return true;
        return distanceKm(lat1, lng1, lat2, lng2) <= COORD_TOLERANCE_KM;
    }

    private static double distanceKm(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return Double.MAX_VALUE;
        double p1 = Math.toRadians(lat1.doubleValue());
        double p2 = Math.toRadians(lat2.doubleValue());
        double dp = p2 - p1;
        double dl = Math.toRadians(lng2.doubleValue() - lng1.doubleValue());
        double x = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(x), Math.sqrt(1 - x));
    }

    private static String textKey(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) sb.append('\u0001').append(norm(p));
        return sb.toString();
    }

    /** Case/whitespace/punctuation-insensitive comparison text. */
    private static String norm(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    private static String summarize(Address a) {
        return String.join(", ", List.of(a.getLine1(), a.getArea(), a.getCity(), a.getPincode())
                .stream().filter(s -> s != null && !s.isBlank()).toList());
    }

    private void validatePincode(AddressInput in) {
        if (in.pincode() != null && !in.pincode().isBlank()
                && !in.pincode().trim().matches("\\d{6}")) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Pincode must be a 6-digit Indian PIN code");
        }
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
        a.setPincode(in.pincode());
        a.setLatitude(in.latitude());
        a.setLongitude(in.longitude());
    }
}
