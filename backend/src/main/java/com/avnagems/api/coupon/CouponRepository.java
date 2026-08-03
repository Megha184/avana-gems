package com.avnagems.api.coupon;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, Long> {
    Optional<Coupon> findByCodeAndActiveTrue(String code);

    /** Duplicate-code check for admin create. (Requirement 3.12) */
    boolean existsByCode(String code);

    /** Duplicate-code check for admin update — ignores the coupon being updated. (Requirement 3.12) */
    boolean existsByCodeAndIdNot(String code, Long id);

    /**
     * Atomically increments {@code used_count} only while the coupon is active and
     * the usage limit allows it (null limit = unlimited). Returns the number of rows
     * updated (1 on success, 0 when exhausted or inactive) — the single guarded
     * UPDATE of LLD-4, so {@code used_count} can never exceed {@code usage_limit}
     * even under concurrent redemptions. Bulk JPQL update — it bypasses the
     * persistence context, so callers must flush/clear before reloading the coupon.
     */
    @Modifying
    @Query("update Coupon c set c.usedCount = c.usedCount + 1 "
            + "where c.id = :id and c.active = true "
            + "and (c.usageLimit is null or c.usedCount < c.usageLimit)")
    int incrementUsedCount(@Param("id") Long id);
}
