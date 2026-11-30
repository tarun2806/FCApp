package com.farmers2customers.order.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.dto.CouponInput;
import com.farmers2customers.order.entity.Coupon;
import com.farmers2customers.order.repository.CouponRedemptionRepository;
import com.farmers2customers.order.repository.CouponRepository;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreSettingRepository;

@Service
@Transactional
public class CouponService {

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final StoreSettingRepository settingRepository;

    public CouponService(CouponRepository couponRepository,
                         CouponRedemptionRepository redemptionRepository,
                         StoreSettingRepository settingRepository) {
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.settingRepository = settingRepository;
    }

    @Transactional(readOnly = true)
    public Page<Coupon> list(Pageable pageable) {
        return couponRepository.findAll(pageable);
    }

    public Coupon create(CouponInput in) {
        validateInput(in);
        if (couponRepository.findByCodeIgnoreCase(in.code().trim()).isPresent()) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Coupon code already exists");
        }
        Coupon c = Coupon.of(in.code().trim(), in.discountType(), in.discountValue());
        apply(c, in);
        return couponRepository.save(c);
    }

    public Coupon update(Long id, CouponInput in) {
        validateInput(in);
        Coupon c = couponRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Coupon not found"));
        couponRepository.findByCodeIgnoreCase(in.code().trim())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> { throw ApiException.conflict(ErrorCode.CONFLICT, "Coupon code already exists"); });
        apply(c, in);
        return couponRepository.save(c);
    }

    private void validateInput(CouponInput in) {
        if ("PERCENT".equals(in.discountType())
                && (in.discountValue().signum() <= 0 || in.discountValue().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "PERCENT discount value must be between 0 and 100");
        }
        if (("FLAT".equals(in.discountType()) || "FREE_DELIVERY".equals(in.discountType()))
                && in.discountValue().signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Discount value cannot be negative");
        }
        if (in.storeId() != null) {
            // FK enforces existence; nothing else needed here.
        }
    }

    private void apply(Coupon c, CouponInput in) {
        c.setCode(in.code().trim().toUpperCase());
        c.setDescription(in.description());
        c.setDiscountType(in.discountType());
        c.setDiscountValue(in.discountValue());
        c.setMaxDiscount(in.maxDiscount());
        c.setMinOrderValue(in.minOrderValue());
        c.setUsageLimit(in.usageLimit());
        c.setPerUserLimit(in.perUserLimit());
        c.setStoreId(in.storeId());
        c.setStartsAt(in.startsAt());
        c.setEndsAt(in.endsAt());
        c.setActive(in.isActive() == null || in.isActive());
    }

    /**
     * Customer-facing validation + discount preview. Returns a result object;
     * never throws for invalid coupons — invalid coupons are data, not errors.
     */
    @Transactional(readOnly = true)
    public CouponValidation validate(String code, Long storeId, BigDecimal cartSubtotal, Long userId) {
        Coupon c = couponRepository.findByCodeIgnoreCase(code == null ? "" : code.trim()).orElse(null);
        String error = validationError(c, storeId, cartSubtotal, userId);
        if (error != null) {
            return new CouponValidation(false, BigDecimal.ZERO, error);
        }
        BigDecimal discount;
        if ("FREE_DELIVERY".equals(c.getDiscountType())) {
            discount = deliveryFeeFor(storeId);
        } else {
            BigDecimal raw = "PERCENT".equals(c.getDiscountType())
                    ? cartSubtotal.multiply(c.getDiscountValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                    : c.getDiscountValue();
            if (c.getMaxDiscount() != null) raw = raw.min(c.getMaxDiscount());
            discount = raw.min(cartSubtotal == null ? BigDecimal.ZERO : cartSubtotal);
        }
        return new CouponValidation(true, discount, null);
    }

    public record CouponValidation(boolean valid, BigDecimal discountAmount, String reason) {}

    /** Shared rule check — mirrors CheckoutService.couponError semantics. */
    public String validationError(Coupon c, Long storeId, BigDecimal subtotal, Long userId) {
        if (c == null) return "Coupon not found";
        if (!c.isActive()) return "Coupon is not active";
        Instant now = Instant.now();
        if (c.getStartsAt() != null && now.isBefore(c.getStartsAt())) return "Coupon not yet valid";
        if (c.getEndsAt() != null && now.isAfter(c.getEndsAt())) return "Coupon expired";
        if (c.getStoreId() != null && !c.getStoreId().equals(storeId)) return "Coupon not valid at this outlet";
        if (c.getMinOrderValue() != null && (subtotal == null || subtotal.compareTo(c.getMinOrderValue()) < 0)) {
            return "Order below coupon minimum " + c.getMinOrderValue();
        }
        if (c.getUsageLimit() != null
                && redemptionRepository.countByCouponId(c.getId()) >= c.getUsageLimit()) {
            return "Coupon usage limit reached";
        }
        if (c.getPerUserLimit() != null && userId != null
                && redemptionRepository.countByCouponIdAndUserId(c.getId(), userId) >= c.getPerUserLimit()) {
            return "Coupon per-user limit reached";
        }
        return null;
    }

    private BigDecimal deliveryFeeFor(Long storeId) {
        if (storeId == null) return BigDecimal.ZERO;
        return settingRepository.findByStoreIdAndSettingKey(storeId, "delivery_fee")
                .map(StoreSetting::getSettingValue)
                .map(v -> {
                    try { return new BigDecimal(v.trim()); }
                    catch (Exception e) { return BigDecimal.ZERO; }
                }).orElse(BigDecimal.ZERO);
    }
}
