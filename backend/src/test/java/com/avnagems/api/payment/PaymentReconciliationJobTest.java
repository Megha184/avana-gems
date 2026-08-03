package com.avnagems.api.payment;

import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.RefundInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The reconciliation polling job (LLD-8): candidates resolved from Razorpay
 * status-fetch responses converge on the SHARED PaymentService cores —
 * captured → confirmPaid, all-failed → markFailed, otherwise no-op; a fetch
 * failure is logged per candidate and never blocks the batch or mutates any
 * row; processed refunds converge on markRefunded.
 * (Requirements 1.18, 1.22, 1.23, 1.24, 1.25, 1.26)
 */
class PaymentReconciliationJobTest {

    private static final Long ORDER_ID = 42L;
    private static final String RZP_ORDER = "order_ABC123";

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final RazorpayClient razorpayClient = mock(RazorpayClient.class);
    private final PaymentService paymentService = mock(PaymentService.class);
    private final PaymentReconciliationJob job = new PaymentReconciliationJob(
            jdbc, paymentRepository, razorpayClient, paymentService,
            new RazorpayProperties(), new ObjectMapper());

    @SuppressWarnings("unchecked")
    private void stubCandidates(PaymentReconciliationJob.PendingCandidate... candidates) {
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any()))
                .thenReturn(List.of(candidates));
    }

    private static PaymentReconciliationJob.PendingCandidate candidate(
            Long orderId, String razorpayOrderId) {
        return new PaymentReconciliationJob.PendingCandidate(orderId, razorpayOrderId);
    }

    private static RazorpayPayment payment(String id, String status, String method) {
        return new RazorpayPayment(id, RZP_ORDER, status, 150000L, method, null, null);
    }

    @Nested
    class ReconcilePendingPayments {

        @Test
        void capturedPaymentConfirmsThroughSharedCore() {
            // Requirement 1.23 — captured observed → confirmPaid (same core as webhook)
            stubCandidates(candidate(ORDER_ID, RZP_ORDER));
            when(razorpayClient.fetchPaymentsForOrder(RZP_ORDER)).thenReturn(List.of(
                    payment("pay_failed", "failed", "card"),
                    payment("pay_ok", "captured", "upi")));

            job.reconcilePendingPayments();

            ArgumentCaptor<CapturedPayment> captor = ArgumentCaptor.forClass(CapturedPayment.class);
            verify(paymentService).confirmPaid(eq(ORDER_ID), captor.capture());
            assertThat(captor.getValue().razorpayPaymentId()).isEqualTo("pay_ok");
            assertThat(captor.getValue().method()).isEqualTo("upi");
            assertThat(captor.getValue().rawPayload().get("status").asText())
                    .isEqualTo("captured");
            verify(paymentService, never()).markFailed(any());
        }

        @Test
        void allAttemptsFailedMarksOrderFailed() {
            // Requirement 1.24 — every fetched payment failed → markFailed
            stubCandidates(candidate(ORDER_ID, RZP_ORDER));
            when(razorpayClient.fetchPaymentsForOrder(RZP_ORDER)).thenReturn(List.of(
                    payment("pay_1", "failed", "upi"),
                    payment("pay_2", "failed", "card")));

            job.reconcilePendingPayments();

            verify(paymentService).markFailed(ORDER_ID);
            verify(paymentService, never()).confirmPaid(any(), any());
        }

        @Test
        void mixedOutcomesAreANoOpUntilNextCycle() {
            // Still-authorized / pending attempts → no transition, retry next cycle
            stubCandidates(candidate(ORDER_ID, RZP_ORDER));
            when(razorpayClient.fetchPaymentsForOrder(RZP_ORDER)).thenReturn(List.of(
                    payment("pay_1", "failed", "upi"),
                    payment("pay_2", "authorized", "card")));

            job.reconcilePendingPayments();

            verifyNoInteractions(paymentService);
        }

        @Test
        void noPaymentAttemptsYetIsANoOp() {
            stubCandidates(candidate(ORDER_ID, RZP_ORDER));
            when(razorpayClient.fetchPaymentsForOrder(RZP_ORDER)).thenReturn(List.of());

            job.reconcilePendingPayments();

            verifyNoInteractions(paymentService);
        }

        @Test
        void fetchFailureIsLoggedAndNeverBlocksTheBatch() {
            // Requirement 1.26 — exception caught per candidate, loop continues,
            // no service calls for the failing candidate, next candidate processed
            stubCandidates(candidate(ORDER_ID, RZP_ORDER), candidate(43L, "order_DEF456"));
            when(razorpayClient.fetchPaymentsForOrder(RZP_ORDER))
                    .thenThrow(new RuntimeException("razorpay down"));
            when(razorpayClient.fetchPaymentsForOrder("order_DEF456")).thenReturn(List.of(
                    new RazorpayPayment("pay_2", "order_DEF456", "captured",
                            99900L, "upi", null, null)));

            job.reconcilePendingPayments();

            // Failing candidate untouched; the batch continued to the next one.
            verify(paymentService, never()).confirmPaid(eq(ORDER_ID), any());
            verify(paymentService, never()).markFailed(ORDER_ID);
            verify(paymentService).confirmPaid(eq(43L), any());
        }

        @Test
        void noCandidatesMeansNoRazorpayCalls() {
            stubCandidates();

            job.reconcilePendingPayments();

            verifyNoInteractions(razorpayClient, paymentService);
        }
    }

    @Nested
    class ReconcilePendingRefunds {

        private Payment refundPendingRow() {
            Payment p = new Payment();
            p.setOrderId(ORDER_ID);
            p.setRazorpayOrderId(RZP_ORDER);
            p.setAmount(new BigDecimal("1500.00"));
            p.setStatus(PaymentStatus.REFUND_PENDING);
            p.setRazorpayRefundId("rfnd_1");
            return p;
        }

        @Test
        void processedRefundConvergesOnMarkRefunded() {
            // Requirement 1.25 — processed refund → shared idempotent markRefunded
            when(paymentRepository.findByStatusAndRazorpayRefundIdIsNotNull(
                    PaymentStatus.REFUND_PENDING)).thenReturn(List.of(refundPendingRow()));
            when(razorpayClient.fetchRefund("rfnd_1")).thenReturn(
                    new RazorpayRefund("rfnd_1", "pay_1", 150000L, "processed"));

            job.reconcilePendingRefunds();

            ArgumentCaptor<RefundInfo> captor = ArgumentCaptor.forClass(RefundInfo.class);
            verify(paymentService).markRefunded(eq(ORDER_ID), captor.capture());
            assertThat(captor.getValue().razorpayRefundId()).isEqualTo("rfnd_1");
            // paise → rupees conversion
            assertThat(captor.getValue().amount()).isEqualByComparingTo("1500.00");
        }

        @Test
        void stillPendingRefundIsANoOp() {
            when(paymentRepository.findByStatusAndRazorpayRefundIdIsNotNull(
                    PaymentStatus.REFUND_PENDING)).thenReturn(List.of(refundPendingRow()));
            when(razorpayClient.fetchRefund("rfnd_1")).thenReturn(
                    new RazorpayRefund("rfnd_1", "pay_1", 150000L, "pending"));

            job.reconcilePendingRefunds();

            verifyNoInteractions(paymentService);
        }

        @Test
        void refundFetchFailureIsLoggedAndRetriedNextCycle() {
            // Requirement 1.26 — fetch failure: logged, nothing changed, no error surfaced
            when(paymentRepository.findByStatusAndRazorpayRefundIdIsNotNull(
                    PaymentStatus.REFUND_PENDING)).thenReturn(List.of(refundPendingRow()));
            when(razorpayClient.fetchRefund("rfnd_1"))
                    .thenThrow(new RuntimeException("razorpay down"));

            job.reconcilePendingRefunds();   // must not throw

            verifyNoInteractions(paymentService);
        }
    }
}
