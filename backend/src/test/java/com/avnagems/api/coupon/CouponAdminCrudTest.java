package com.avnagems.api.coupon;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.coupon.dto.CouponDto;
import com.avnagems.api.coupon.dto.CouponWriteRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Admin coupon CRUD write validation and conflict handling.
 * (Requirements 3.11, 3.12)
 */
class CouponAdminCrudTest {

    private final CouponRepository repository = mock(CouponRepository.class);
    private final CouponService service = new CouponService(repository);

    private static CouponWriteRequest percent(String code, String value) {
        return new CouponWriteRequest(code, CouponType.PERCENT,
                new BigDecimal(value), null, null, null, null);
    }

    @Test
    void createNormalizesCodeAndPersists() {
        when(repository.existsByCode("WELCOME10")).thenReturn(false);
        when(repository.save(any(Coupon.class))).thenAnswer(inv -> inv.getArgument(0));

        CouponDto dto = service.create(percent("  welcome10 ", "10"));

        assertThat(dto.code()).isEqualTo("WELCOME10");
        assertThat(dto.value()).isEqualByComparingTo("10.00");
        assertThat(dto.active()).isTrue();
        assertThat(dto.usedCount()).isZero();
    }

    @Test
    void evaluateForQuoteRejectsExhaustedCouponImmediately() {
        Coupon c = new Coupon();
        c.setCode("TWOONLY");
        c.setType(CouponType.FLAT);
        c.setValue(new BigDecimal("100"));
        c.setMinOrder(BigDecimal.ZERO);
        c.setUsageLimit(2);
        c.setUsedCount(2);
        c.setActive(true);
        when(repository.findByCodeAndActiveTrue("TWOONLY")).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.evaluateForQuote("twoonly", new BigDecimal("1000")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(ex.getCode()).isEqualTo("COUPON_EXHAUSTED");
                });
    }

    @Test
    void evaluateForQuoteRejectsExpiredCoupon() {
        Coupon c = new Coupon();
        c.setCode("OLD10");
        c.setType(CouponType.PERCENT);
        c.setValue(BigDecimal.TEN);
        c.setMinOrder(BigDecimal.ZERO);
        c.setValidTo(Instant.now().minusSeconds(60));
        c.setActive(true);
        when(repository.findByCodeAndActiveTrue("OLD10")).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.evaluateForQuote("OLD10", new BigDecimal("1000")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(ex.getCode()).isEqualTo("COUPON_EXPIRED");
                });
    }

    @Test
    void percentValueAboveHundredIsRejectedNamingValueAndPersistsNothing() {
        assertThatThrownBy(() -> service.create(percent("SAVE", "100.01")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("COUPON_WRITE_INVALID");
                    assertThat(ex.getMessage()).contains("value");
                })
                .isInstanceOf(ApiException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void negativeFlatValueIsRejectedNamingValue() {
        CouponWriteRequest req = new CouponWriteRequest("FLAT50", CouponType.FLAT,
                new BigDecimal("-1"), null, null, null, null);
        assertThatThrownBy(() -> service.create(req))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).contains("value");
                });
        verify(repository, never()).save(any());
    }

    @Test
    void negativeMinOrderAndUsageLimitAreRejectedNamingTheField() {
        CouponWriteRequest badMin = new CouponWriteRequest("SAVE10", CouponType.PERCENT,
                BigDecimal.TEN, new BigDecimal("-0.01"), null, null, null);
        assertThatThrownBy(() -> service.create(badMin))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getMessage()).contains("min_order"));

        CouponWriteRequest badLimit = new CouponWriteRequest("SAVE10", CouponType.PERCENT,
                BigDecimal.TEN, null, null, null, -1);
        assertThatThrownBy(() -> service.create(badLimit))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getMessage()).contains("usage_limit"));
        verify(repository, never()).save(any());
    }

    @Test
    void validFromAfterValidToIsRejectedNamingTheWindow() {
        Instant now = Instant.now();
        CouponWriteRequest req = new CouponWriteRequest("SAVE10", CouponType.PERCENT,
                BigDecimal.TEN, null, now, now.minusSeconds(1), null);
        assertThatThrownBy(() -> service.create(req))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).contains("valid_from");
                });
        verify(repository, never()).save(any());
    }

    @Test
    void badCodePatternIsRejectedWithoutLookup() {
        assertThatThrownBy(() -> service.create(percent("a!", "10")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).contains("code");
                });
        verify(repository, never()).existsByCode(any());
        verify(repository, never()).save(any());
    }

    @Test
    void duplicateNormalizedCodeOnCreateConflictsAndPersistsNothing() {
        when(repository.existsByCode("WELCOME10")).thenReturn(true);
        assertThatThrownBy(() -> service.create(percent("welcome10", "10")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("COUPON_CODE_TAKEN");
                });
        verify(repository, never()).save(any());
    }

    @Test
    void duplicateNormalizedCodeOnAnotherCouponAtUpdateConflictsAndPersistsNothing() {
        Coupon existing = new Coupon();
        existing.setCode("OLD");
        existing.setType(CouponType.FLAT);
        existing.setValue(new BigDecimal("5.00"));
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.existsByCodeAndIdNot("WELCOME10", 7L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(7L, percent("welcome10", "10")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("COUPON_CODE_TAKEN");
                });
        verify(repository, never()).save(any());
        assertThat(existing.getCode()).isEqualTo("OLD");
    }

    @Test
    void updateUnknownIdIsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(99L, percent("SAVE10", "10")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("COUPON_NOT_FOUND");
                });
    }

    @Test
    void deactivateSetsActiveFalseAndPreservesDefinition() {
        Coupon existing = new Coupon();
        existing.setCode("WELCOME10");
        existing.setType(CouponType.PERCENT);
        existing.setValue(new BigDecimal("10.00"));
        existing.setUsedCount(3);
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Coupon.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(7L);

        assertThat(existing.isActive()).isFalse();
        assertThat(existing.getUsedCount()).isEqualTo(3);
        assertThat(existing.getCode()).isEqualTo("WELCOME10");
    }
}
