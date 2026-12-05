package com.avnagems.api.coupon.dto;

import com.avnagems.api.coupon.CouponType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Admin create/update request. The code is normalized to uppercase and must
 * match {@code ^[A-Z0-9_-]{3,40}$} after normalization. Semantic rules
 * (PERCENT value within [0, 100], non-negative amounts, ordered validity
 * window) are enforced by {@code CouponService} before anything is persisted.
 * (Requirement 3.11)
 */
public record CouponWriteRequest(
        @NotBlank String code,
        @NotNull CouponType type,
        @NotNull BigDecimal value,
        BigDecimal minOrder,
        Instant validFrom,
        Instant validTo,
        Integer usageLimit,
        Integer perUserLimit) {

    public CouponWriteRequest(
            String code,
            CouponType type,
            BigDecimal value,
            BigDecimal minOrder,
            Instant validFrom,
            Instant validTo,
            Integer usageLimit) {
        this(code, type, value, minOrder, validFrom, validTo, usageLimit, null);
    }
}
