package com.avnagems.api.coupon.dto;

import com.avnagems.api.coupon.CouponType;
import java.math.BigDecimal;
import java.time.Instant;

/** Admin read view of a coupon. */
public record CouponDto(
        Long id,
        String code,
        CouponType type,
        BigDecimal value,
        BigDecimal minOrder,
        Instant validFrom,
        Instant validTo,
        Integer usageLimit,
        Integer perUserLimit,
        int usedCount,
        boolean active,
        Instant createdAt) {
}
