package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.coupon.Coupon;
import com.avnagems.api.coupon.CouponRepository;
import com.avnagems.api.coupon.CouponService;
import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.RefundInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The SHARED confirmation core (LLD-3): guarded PENDING_PAYMENT (the only
 * legal source status) → PAID transition, the {@code stock_decremented}
 * exactly-once gate, the per-line stock guard, quiet coupon redemption, and
 * marking the payment CAPTURED. DB access is mocked at the
 * {@link JdbcTemplate} boundary; the guarded UPDATEs are identified by their
 * distinguishing SQL fragments.
 * (Requirements 1.2, 1.3, 1.17, 1.23, 3.2, 3.15)
 */
class PaymentConfirmationTest {

    private static final Long ORDER_ID = 42L;
    private static final String SQL_PAID = "status = 'PAID'";
    private static final String SQL_FLAG = "stock_decremented = TRUE";
    private static final String SQL_STOCK = "stock_qty = stock_qty - ?";
    private static final String SQL_FAILED = "status = 'PAYMENT_FAILED'";
    private static final String SQL_REFUNDED = "status = 'REFUNDED'";
    private static final String SQL_REFUND_CLAIM = "SET status = 'REFUND_PENDING'";

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final CouponRepository couponRepository = mock(CouponRepository.class);
    private final CouponService couponService = mock(CouponService.class);
    private final RazorpayClient razorpayClient = mock(RazorpayClient.class);
    private final PaymentService service;

    PaymentConfirmationTest() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret("key_secret");
        props.setWebhookSecret("whsec");
        service = new PaymentService(razorpayClient, paymentRepository,
                mock(PaymentOrderRepository.class), new SignatureVerifier(props), props,
                jdbc, couponRepository, couponService);
    }

    private static CapturedPayment capturedPayment() {
        return new CapturedPayment("pay_1", "upi",
                new ObjectMapper().createObjectNode().put("event", "payment.captured"));
    }

    private Payment paymentRow() {
        Payment p = new Payment();
        p.setOrderId(ORDER_ID);
        p.setRazorpayOrderId("order_ABC123");
        p.setAmount(new BigDecimal("1500.00"));
        p.setStatus(PaymentStatus.SIGNATURE_VERIFIED);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(p));
        return p;
    }

    private void winsGuardedTransition() {
        when(jdbc.update(contains(SQL_PAID), eq(ORDER_ID))).thenReturn(1);
        when(jdbc.update(contains(SQL_FLAG), eq(ORDER_ID))).thenReturn(1);
    }

    private void hasLines(PaymentService.OrderLine... lines) {
        when(jdbc.query(anyString(),
                ArgumentMatchers.<RowMapper<PaymentService.OrderLine>>any(), eq(ORDER_ID)))
                .thenReturn(List.of(lines));
    }

    private void hasCouponIds(Long... ids) {
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(ORDER_ID)))
                .thenReturn(List.of(ids));
    }

    @Test
    void winnerPathDecrementsStockAndMarksPaymentCaptured() {
        winsGuardedTransition();
        hasLines(new PaymentService.OrderLine(10L, 2), new PaymentService.OrderLine(11L, 1));
        hasCouponIds();
        when(jdbc.update(contains(SQL_STOCK), any(), any(), any())).thenReturn(1);
        Payment payment = paymentRow();

        service.confirmPaid(ORDER_ID, capturedPayment());

        // Guarded per-line decrements with the stock_qty >= qty row guard.
        verify(jdbc).update(contains(SQL_STOCK), eq(2), eq(10L), eq(2));
        verify(jdbc).update(contains(SQL_STOCK), eq(1), eq(11L), eq(1));
        // Payment marked CAPTURED with id, method, and raw payload recorded.
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(payment.getRazorpayPaymentId()).isEqualTo("pay_1");
        assertThat(payment.getMethod()).isEqualTo("upi");
        assertThat(payment.getRawPayload()).isNotNull();
        verify(paymentRepository).save(payment);
        // No coupon on the order → no redemption.
        verifyNoInteractions(couponRepository, couponService);
    }

    @Test
    void zeroRowTransitionIsANoOpWithNoSideEffects() {
        // Another path already confirmed (or the order EXPIRED): guarded
        // update matches zero rows — mock default 0.
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of("PAID"));

        service.confirmPaid(ORDER_ID, capturedPayment());

        verify(jdbc, never()).update(contains(SQL_FLAG), eq(ORDER_ID));
        verify(jdbc, never()).update(contains(SQL_STOCK), any(), any(), any());
        verifyNoInteractions(paymentRepository, couponRepository, couponService);
    }

    @Test
    void expiredOrderIsNeverConfirmed() {
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of("EXPIRED"));

        // Requirement 1.18: logged for manual reconciliation, no transition,
        // no side effects, and no exception (the webhook still returns 200).
        assertThatCode(() -> service.confirmPaid(ORDER_ID, capturedPayment()))
                .doesNotThrowAnyException();
        verify(jdbc, never()).update(contains(SQL_FLAG), eq(ORDER_ID));
        verifyNoInteractions(paymentRepository, couponRepository, couponService);
    }

    @Test
    void paymentFailedOrderIsNeverConfirmed() {
        // Requirements 1.2, 9.1 / LLD-3: the state machine defines no
        // PAYMENT_FAILED→PAID edge — a capture retry arriving for a
        // PAYMENT_FAILED order matches zero rows in the PENDING_PAYMENT-only
        // guard (mock default 0), is logged for manual reconciliation, and
        // produces no stock or coupon side effects.
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of("PAYMENT_FAILED"));

        assertThatCode(() -> service.confirmPaid(ORDER_ID, capturedPayment()))
                .doesNotThrowAnyException();
        verify(jdbc, never()).update(contains(SQL_FLAG), eq(ORDER_ID));
        verify(jdbc, never()).update(contains(SQL_STOCK), any(), any(), any());
        verifyNoInteractions(paymentRepository, couponRepository, couponService);
    }

    @Test
    void flagAlreadyFlippedSkipsStockAndCouponButStillMarksCaptured() {
        // Status guard passes but the exactly-once gate does not (flag already
        // flipped): side effects are skipped, capture is still recorded.
        when(jdbc.update(contains(SQL_PAID), eq(ORDER_ID))).thenReturn(1);
        when(jdbc.update(contains(SQL_FLAG), eq(ORDER_ID))).thenReturn(0);
        Payment payment = paymentRow();

        service.confirmPaid(ORDER_ID, capturedPayment());

        verify(jdbc, never()).update(contains(SQL_STOCK), any(), any(), any());
        verifyNoInteractions(couponRepository, couponService);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        verify(paymentRepository).save(payment);
    }

    @Test
    void oversellLineIsFlaggedAndProcessingContinues() {
        winsGuardedTransition();
        hasLines(new PaymentService.OrderLine(10L, 5), new PaymentService.OrderLine(11L, 1));
        hasCouponIds();
        // First line crosses zero (guard matches no row); second succeeds.
        when(jdbc.update(contains(SQL_STOCK), eq(5), eq(10L), eq(5))).thenReturn(0);
        when(jdbc.update(contains(SQL_STOCK), eq(1), eq(11L), eq(1))).thenReturn(1);
        Payment payment = paymentRow();

        // Requirement 1.3: the oversell is alert-logged for manual review and
        // the confirmation completes — never a thrown error / failed webhook.
        assertThatCode(() -> service.confirmPaid(ORDER_ID, capturedPayment()))
                .doesNotThrowAnyException();
        verify(jdbc).update(contains(SQL_STOCK), eq(1), eq(11L), eq(1));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void couponOnOrderIsRedeemedQuietlyExactlyOnce() {
        winsGuardedTransition();
        hasLines();
        hasCouponIds(7L);
        Coupon coupon = new Coupon();
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));
        when(couponService.redeemQuietly(coupon)).thenReturn(true);
        paymentRow();

        service.confirmPaid(ORDER_ID, capturedPayment());

        verify(couponService).redeemQuietly(coupon);
    }

    @Test
    void confirmsPaidAndClearsCartWhenRequested() {
        winsGuardedTransition();
        hasLines();
        when(jdbc.queryForList(contains("coupon_id"), eq(Long.class), eq(ORDER_ID)))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("clear_cart_on_paid"), eq(Long.class), eq(ORDER_ID)))
                .thenReturn(List.of(99L));
        paymentRow();

        service.confirmPaid(ORDER_ID, capturedPayment());

        verify(jdbc).update(contains("DELETE FROM cart_items"), eq(99L));
    }

    @Test
    void failedQuietCouponRedemptionNeverFailsTheConfirmation() {
        winsGuardedTransition();
        hasLines();
        hasCouponIds(7L);
        Coupon coupon = new Coupon();
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));
        when(couponService.redeemQuietly(coupon)).thenReturn(false); // exhausted/deactivated
        Payment payment = paymentRow();

        // Requirement 3.15: flagged for admin review, webhook still succeeds.
        assertThatCode(() -> service.confirmPaid(ORDER_ID, capturedPayment()))
                .doesNotThrowAnyException();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void markFailedUsesTheStatusGuardedUpdateAndMarksThePaymentFailed() {
        // Requirement 1.13: payment.failed for a PENDING_PAYMENT order —
        // guarded order transition plus the payment row moved to FAILED.
        when(jdbc.update(contains(SQL_FAILED), eq(ORDER_ID))).thenReturn(1);
        Payment payment = paymentRow();

        service.markFailed(ORDER_ID);

        verify(jdbc).update(contains(SQL_FAILED), eq(ORDER_ID));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(paymentRepository).save(payment);
    }

    @Test
    void markFailedNeverDowngradesACapturedPayment() {
        // Defensive guard mirroring verify(): even if the order transition
        // matched, a CAPTURED/REFUND* payment row is left untouched.
        when(jdbc.update(contains(SQL_FAILED), eq(ORDER_ID))).thenReturn(1);
        Payment payment = paymentRow();
        payment.setStatus(PaymentStatus.CAPTURED);

        service.markFailed(ORDER_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void markFailedZeroRowMatchIsANoOp() {
        // Order already PAID (or EXPIRED): guard matches nothing — mock default 0.
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of("PAID"));

        assertThatCode(() -> service.markFailed(ORDER_ID)).doesNotThrowAnyException();
        // The payment row is untouched when the order guard does not match.
        verifyNoInteractions(paymentRepository, couponRepository, couponService);
    }

    // ------------------------------------------------------------------
    // Refund flow (Requirements 1.14, 1.15, 1.21)
    // ------------------------------------------------------------------

    private void orderStatusIs(String status) {
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of(status));
    }

    /** A CAPTURED payment row with a Razorpay payment id — refundable. */
    private Payment capturedRow() {
        Payment p = paymentRow();
        p.setStatus(PaymentStatus.CAPTURED);
        p.setRazorpayPaymentId("pay_1");
        return p;
    }

    private void winsRefundClaim() {
        when(jdbc.update(contains(SQL_REFUND_CLAIM), nullable(Object.class))).thenReturn(1);
    }

    @Test
    void fullRefundOnPaidOrderRecordsRefundIntentAsPending() {
        // Requirement 1.14: PAID + captured payment → Razorpay refund call
        // (null amount = full) and the intent recorded as REFUND_PENDING.
        orderStatusIs("PAID");
        winsRefundClaim();
        Payment payment = capturedRow();
        when(razorpayClient.createRefund("pay_1", null))
                .thenReturn(new RazorpayRefund("rfnd_1", "pay_1", 150000L, "pending"));

        service.refund(ORDER_ID, null, "customer request");

        verify(razorpayClient).createRefund("pay_1", null);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(payment.getRazorpayRefundId()).isEqualTo("rfnd_1");
        assertThat(payment.getRefundAmount()).isEqualByComparingTo("1500.00");
        verify(paymentRepository).save(payment);
    }

    @Test
    void fullAmountRefundOnDeliveredOrderIsAccepted() {
        // FIX 2: a supplied amount equal to the full captured amount is accepted
        // and always sent to Razorpay as a full refund (null paise).
        orderStatusIs("DELIVERED");
        winsRefundClaim();
        Payment payment = capturedRow(); // captured 1500.00
        when(razorpayClient.createRefund("pay_1", null))
                .thenReturn(new RazorpayRefund("rfnd_2", "pay_1", 150000L, "pending"));

        service.refund(ORDER_ID, new BigDecimal("1500.00"), null);

        verify(razorpayClient).createRefund("pay_1", null);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(payment.getRazorpayRefundId()).isEqualTo("rfnd_2");
        assertThat(payment.getRefundAmount()).isEqualByComparingTo("1500.00");
    }

    @Test
    void partialRefundIsRejectedWith422AndNothingChanged() {
        // FIX 2: v1 supports full refunds only — a partial amount is rejected
        // before the claim and the Razorpay call, leaving everything unchanged.
        orderStatusIs("PAID");
        Payment payment = capturedRow(); // captured 1500.00

        assertThatThrownBy(() -> service.refund(ORDER_ID, new BigDecimal("500.00"), null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(ex.getCode()).isEqualTo("PARTIAL_REFUND_NOT_SUPPORTED");
                });
        verifyNoInteractions(razorpayClient);
        verify(jdbc, never()).update(contains(SQL_REFUND_CLAIM), nullable(Object.class));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void concurrentRefundLoserIsRejectedWithoutCallingRazorpay() {
        // FIX 1: the guarded status claim matched zero rows (another refund won
        // the race), so createRefund is never reached — REFUND_NOT_ALLOWED (409).
        orderStatusIs("PAID");
        when(jdbc.update(contains(SQL_REFUND_CLAIM), nullable(Object.class))).thenReturn(0);
        Payment payment = capturedRow();

        assertThatThrownBy(() -> service.refund(ORDER_ID, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("REFUND_NOT_ALLOWED");
                });
        verifyNoInteractions(razorpayClient);
        verify(paymentRepository, never()).save(any());
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void secondSequentialRefundDoesNotCallRazorpayAgain() {
        // FIX 1: after the first refund moves the payment out of CAPTURED, a
        // second attempt is rejected and createRefund fires exactly once total.
        orderStatusIs("PAID");
        winsRefundClaim();
        Payment payment = capturedRow();
        when(razorpayClient.createRefund("pay_1", null))
                .thenReturn(new RazorpayRefund("rfnd_1", "pay_1", 150000L, "pending"));

        service.refund(ORDER_ID, null, "customer request");
        assertThatThrownBy(() -> service.refund(ORDER_ID, null, "customer request"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("REFUND_NOT_ALLOWED");
                });

        verify(razorpayClient, times(1)).createRefund(anyString(), any());
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
    }

    @Test
    void refundOnWrongOrderStatusIs409WithNothingChanged() {
        // Requirement 1.21: not PAID/DELIVERED → REFUND_NOT_ALLOWED (409),
        // no Razorpay call, order and payment rows untouched.
        orderStatusIs("PENDING_PAYMENT");

        assertThatThrownBy(() -> service.refund(ORDER_ID, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("REFUND_NOT_ALLOWED");
                });
        verifyNoInteractions(razorpayClient, paymentRepository);
    }

    @Test
    void refundWithoutCapturedPaymentIs409WithNothingChanged() {
        // PAID order but the payment never reached CAPTURED (no payment id).
        orderStatusIs("PAID");
        Payment payment = paymentRow(); // SIGNATURE_VERIFIED, no razorpay_payment_id

        assertThatThrownBy(() -> service.refund(ORDER_ID, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("REFUND_NOT_ALLOWED");
                });
        verifyNoInteractions(razorpayClient);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SIGNATURE_VERIFIED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void markRefundedWinnerRecordsRefundOnThePayment() {
        // Requirement 1.15: guarded PAID/DELIVERED → REFUNDED transition wins
        // → refund id, amount, and payload recorded, payment REFUNDED.
        when(jdbc.update(contains(SQL_REFUNDED), eq(ORDER_ID))).thenReturn(1);
        Payment payment = capturedRow();
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        RefundInfo info = new RefundInfo("rfnd_1", new BigDecimal("1500.00"),
                new ObjectMapper().createObjectNode().put("event", "refund.processed"));

        service.markRefunded(ORDER_ID, info);

        verify(jdbc).update(contains(SQL_REFUNDED), eq(ORDER_ID));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getRazorpayRefundId()).isEqualTo("rfnd_1");
        assertThat(payment.getRefundAmount()).isEqualByComparingTo("1500.00");
        assertThat(payment.getRawPayload()).isNotNull();
        verify(paymentRepository).save(payment);
    }

    @Test
    void markRefundedZeroRowMatchIsAnIdempotentNoOp() {
        // Duplicate refund.processed delivery (or webhook/poll race loser):
        // the order is already REFUNDED — guard matches nothing, mock default 0.
        orderStatusIs("REFUNDED");
        RefundInfo info = new RefundInfo("rfnd_1", new BigDecimal("1500.00"), null);

        assertThatCode(() -> service.markRefunded(ORDER_ID, info))
                .doesNotThrowAnyException();
        // The payment row is untouched when the order guard does not match.
        verifyNoInteractions(paymentRepository, razorpayClient);
    }
}
