package com.avnagems.api.coupon;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.coupon.dto.CouponDto;
import com.avnagems.api.coupon.dto.CouponWriteRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponService {

    static final String CODE_WRITE_INVALID = "COUPON_WRITE_INVALID";
    static final String CODE_CODE_TAKEN = "COUPON_CODE_TAKEN";
    static final String CODE_NOT_FOUND = "COUPON_NOT_FOUND";

    private static final Logger log = LoggerFactory.getLogger(CouponService.class);

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,40}$");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CouponRepository repository;

    public CouponService(CouponRepository repository) {
        this.repository = repository;
    }

    /**
     * Evaluates a coupon code against an order subtotal for the PLACEMENT path.
     * Pure read — never mutates {@code used_count}.
     *
     * <p>The code is normalized to uppercase before lookup; codes not matching
     * {@code ^[A-Z0-9_-]{3,40}$} are rejected with COUPON_INVALID (400) without
     * any lookup. Applicability failures map to: unknown/inactive →
     * COUPON_INVALID (400); outside the inclusive [valid_from, valid_to] UTC
     * window (null bound = open-ended) → COUPON_EXPIRED (422); subtotal below
     * min_order → COUPON_MIN_ORDER (422); usage limit reached → COUPON_EXHAUSTED (422).
     */
    @Transactional(readOnly = true)
    public CouponApplication evaluate(String code, BigDecimal subtotal) {
        return evaluate(code, subtotal, true);
    }

    /**
     * Evaluates a coupon code against an order subtotal for the QUOTE path
     * (Requirement 3.10). Identical to {@link #evaluate(String, BigDecimal)}
     * except the exhaustion check is skipped: a quote still returns the computed
     * discount for a coupon whose {@code used_count} has reached its
     * {@code usage_limit}. The exhaustion gate remains enforced only at placement
     * redemption ({@link #redeem}). All other validity checks (validity window,
     * active flag, min_order, percent/flat math) still apply.
     */
    @Transactional(readOnly = true)
    public CouponApplication evaluateForQuote(String code, BigDecimal subtotal) {
        return evaluate(code, subtotal, false);
    }

    private CouponApplication evaluate(String code, BigDecimal subtotal, boolean enforceExhaustion) {
        String normalized = normalize(code);
        if (normalized == null || !CODE_PATTERN.matcher(normalized).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "COUPON_INVALID", "Invalid coupon code");
        }

        Coupon coupon = repository.findByCodeAndActiveTrue(normalized)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "COUPON_INVALID", "Invalid coupon code"));

        Instant now = Instant.now();
        if ((coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom()))
                || (coupon.getValidTo() != null && now.isAfter(coupon.getValidTo()))) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "COUPON_EXPIRED", "Coupon is not valid at this time");
        }
        if (subtotal.compareTo(coupon.getMinOrder()) < 0) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "COUPON_MIN_ORDER",
                    "Order subtotal is below the coupon's minimum order amount");
        }
        if (enforceExhaustion
                && coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "COUPON_EXHAUSTED", "Coupon usage limit reached");
        }

        BigDecimal discount = switch (coupon.getType()) {
            case PERCENT -> subtotal.multiply(coupon.getValue())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            case FLAT -> coupon.getValue().min(subtotal).setScale(2, RoundingMode.HALF_UP);
        };
        return new CouponApplication(coupon, discount, true, null);
    }

    /**
     * Redeems a coupon at order confirmation via a single atomic guarded update
     * (LLD-4): {@code used_count} is incremented exactly once and only while
     * {@code active = TRUE} and {@code used_count < usage_limit} (null limit =
     * unlimited), so the limit can never be exceeded even under concurrency.
     *
     * <p>For the COD placement path. A zero-row match throws
     * {@code COUPON_EXHAUSTED} (422); thrown inside the caller's placement
     * transaction, this rolls back the whole confirmation atomically — no order,
     * lines, or stock changes persist.
     */
    @Transactional
    public void redeem(Coupon coupon) {
        if (repository.incrementUsedCount(coupon.getId()) == 0) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "COUPON_EXHAUSTED", "Coupon usage limit reached");
        }
    }

    /**
     * Redeems a coupon without throwing when the guarded update matches zero
     * rows — for the ONLINE PAID-transition path (LLD-3/LLD-4), where the
     * customer already paid the discounted total locked at placement, so the
     * webhook must not fail. Returns {@code true} when the coupon was redeemed;
     * on {@code false} the redemption was skipped (exhausted or deactivated) and
     * an error is logged — the caller must flag the order for admin review.
     */
    @Transactional
    public boolean redeemQuietly(Coupon coupon) {
        boolean redeemed = repository.incrementUsedCount(coupon.getId()) == 1;
        if (!redeemed) {
            log.error("Coupon {} (code {}) could not be redeemed at PAID transition "
                            + "(exhausted or deactivated); order must be flagged for admin review",
                    coupon.getId(), coupon.getCode());
        }
        return redeemed;
    }

    // ---------------------------------------------------------------
    // Admin CRUD (Requirements 3.11, 3.12, 3.13)
    // ---------------------------------------------------------------

    /**
     * Creates a coupon after write validation. The code is normalized to
     * uppercase; a normalized code already on another coupon yields
     * {@code COUPON_CODE_TAKEN} (409) and nothing is persisted. New coupons
     * start active with {@code used_count = 0}. (Requirements 3.11, 3.12)
     */
    @Transactional
    public CouponDto create(CouponWriteRequest req) {
        String normalized = validateWrite(req);
        if (repository.existsByCode(normalized)) {
            throw codeTaken(normalized);
        }
        Coupon coupon = new Coupon();
        apply(coupon, req, normalized);
        return toDto(repository.save(coupon));
    }

    /** All coupons including inactive ones (admin view), newest first. (Requirement 3.13) */
    @Transactional(readOnly = true)
    public List<CouponDto> list() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(CouponService::toDto)
                .toList();
    }

    /**
     * Updates an existing coupon's definition after write validation; the
     * active flag and {@code used_count} are untouched. A normalized code
     * already on another coupon yields {@code COUPON_CODE_TAKEN} (409) and
     * nothing is persisted. (Requirements 3.11, 3.12)
     *
     * @throws ApiException 404 {@code COUPON_NOT_FOUND} when no coupon has that id
     */
    @Transactional
    public CouponDto update(Long id, CouponWriteRequest req) {
        String normalized = validateWrite(req);
        Coupon coupon = repository.findById(id)
                .orElseThrow(CouponService::notFound);
        if (repository.existsByCodeAndIdNot(normalized, id)) {
            throw codeTaken(normalized);
        }
        apply(coupon, req, normalized);
        return toDto(repository.save(coupon));
    }

    /**
     * Deactivates a coupon so it no longer applies at quote or placement;
     * historical orders keep their locked discount. Idempotent for an
     * already-inactive coupon. (Requirement 3.13)
     *
     * @throws ApiException 404 {@code COUPON_NOT_FOUND} when no coupon has that id
     */
    @Transactional
    public void deactivate(Long id) {
        Coupon coupon = repository.findById(id)
                .orElseThrow(CouponService::notFound);
        coupon.setActive(false);
        repository.save(coupon);
    }

    /**
     * Write validation per Requirement 3.11. Failures throw a 400
     * {@code COUPON_WRITE_INVALID} naming the failing field, before anything
     * is persisted. Returns the normalized (uppercase) code.
     */
    private static String validateWrite(CouponWriteRequest req) {
        String normalized = normalize(req.code());
        if (normalized == null || !CODE_PATTERN.matcher(normalized).matches()) {
            throw writeInvalid("code must match ^[A-Z0-9_-]{3,40}$ after uppercase normalization");
        }
        if (req.value().signum() < 0) {
            throw writeInvalid("value must be non-negative");
        }
        if (req.type() == CouponType.PERCENT && req.value().compareTo(HUNDRED) > 0) {
            throw writeInvalid("value must be within 0 to 100 for a PERCENT coupon");
        }
        if (req.minOrder() != null && req.minOrder().signum() < 0) {
            throw writeInvalid("min_order must be non-negative when provided");
        }
        if (req.usageLimit() != null && req.usageLimit() < 0) {
            throw writeInvalid("usage_limit must be non-negative when provided");
        }
        if (req.perUserLimit() != null && req.perUserLimit() < 1) {
            throw writeInvalid("per_user_limit must be at least 1 when provided");
        }
        if (req.validFrom() != null && req.validTo() != null
                && req.validFrom().isAfter(req.validTo())) {
            throw writeInvalid("valid_from must not be later than valid_to");
        }
        return normalized;
    }

    private static void apply(Coupon coupon, CouponWriteRequest req, String normalizedCode) {
        coupon.setCode(normalizedCode);
        coupon.setType(req.type());
        coupon.setValue(req.value().setScale(2, RoundingMode.HALF_UP));
        coupon.setMinOrder(req.minOrder() == null
                ? BigDecimal.ZERO
                : req.minOrder().setScale(2, RoundingMode.HALF_UP));
        coupon.setValidFrom(req.validFrom());
        coupon.setValidTo(req.validTo());
        coupon.setUsageLimit(req.usageLimit());
        coupon.setPerUserLimit(req.perUserLimit());
    }

    static CouponDto toDto(Coupon c) {
        return new CouponDto(
                c.getId(), c.getCode(), c.getType(), c.getValue(), c.getMinOrder(),
                c.getValidFrom(), c.getValidTo(), c.getUsageLimit(), c.getPerUserLimit(),
                c.getUsedCount(), c.isActive(), c.getCreatedAt());
    }

    private static ApiException writeInvalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, CODE_WRITE_INVALID, message);
    }

    private static ApiException codeTaken(String code) {
        return new ApiException(HttpStatus.CONFLICT, CODE_CODE_TAKEN,
                "Coupon code already in use: " + code);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, CODE_NOT_FOUND, "No coupon with that id");
    }

    private static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
