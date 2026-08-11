package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.RefundInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Webhook processing (LLD-3): signature-first gate, idempotency-ledger
 * insert, duplicate no-op, and event-type dispatch. Uses the real
 * {@link SignatureVerifier} with a fixed webhook secret; DB access is
 * mocked at the {@link JdbcTemplate} boundary.
 * (Requirements 1.5, 1.10, 1.11, 1.12)
 */
class WebhookServiceTest {

    private static final String WEBHOOK_SECRET = "whsec_test";
    private static final String RZP_ORDER_ID = "order_ABC123";

    private static final String CAPTURED_BODY = """
            {"event":"payment.captured","id":"evt_payload_1",\
            "payload":{"payment":{"entity":{"id":"pay_1","order_id":"order_ABC123","status":"captured"}}}}""";

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentService paymentService = mock(PaymentService.class);
    private final WebhookService service;

    WebhookServiceTest() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret("key_secret");
        props.setWebhookSecret(WEBHOOK_SECRET);
        service = new WebhookService(new SignatureVerifier(props), jdbc,
                new ObjectMapper(), paymentRepository, paymentService);
    }

    private static String sign(String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void invalidSignatureIs400WithZeroDatabaseChanges() {
        assertThatThrownBy(() -> service.handleWebhook(CAPTURED_BODY, "bad-signature", "evt_1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("WEBHOOK_SIGNATURE_INVALID");
                });
        // Signature gate fires before any parsing or state change.
        verifyNoInteractions(jdbc, paymentRepository, paymentService);
    }

    @Test
    void missingSignatureHeaderIs400WithZeroDatabaseChanges() {
        assertThatThrownBy(() -> service.handleWebhook(CAPTURED_BODY, null, "evt_1"))
                .isInstanceOfSatisfying(ApiException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("WEBHOOK_SIGNATURE_INVALID"));
        verifyNoInteractions(jdbc, paymentRepository, paymentService);
    }

    @Test
    void validCapturedEventRecordsHeaderEventIdInLedger() {
        Payment payment = new Payment();
        payment.setOrderId(42L);
        payment.setRazorpayOrderId(RZP_ORDER_ID);
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));

        service.handleWebhook(CAPTURED_BODY, sign(CAPTURED_BODY), "evt_header_1");

        verify(jdbc).update(anyString(), eq("evt_header_1"), eq("payment.captured"));
        // Dispatch reached confirmPaid, which resolves the local order id and
        // delegates to the shared confirmation core with the extracted fields.
        verify(paymentRepository).findByRazorpayOrderId(RZP_ORDER_ID);
        ArgumentCaptor<CapturedPayment> captured = ArgumentCaptor.forClass(CapturedPayment.class);
        verify(paymentService).confirmPaid(eq(42L), captured.capture());
        assertThat(captured.getValue().razorpayPaymentId()).isEqualTo("pay_1");
        assertThat(captured.getValue().rawPayload()).isNotNull();
    }

    @Test
    void missingEventIdHeaderFallsBackToPayloadId() {
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.empty());

        service.handleWebhook(CAPTURED_BODY, sign(CAPTURED_BODY), null);

        verify(jdbc).update(anyString(), eq("evt_payload_1"), eq("payment.captured"));
        // No local payment row matched → alert-logged, confirmation core untouched.
        verifyNoInteractions(paymentService);
    }

    @Test
    void duplicateEventIdIsANoOp() {
        // Match the whole varargs array in one matcher (any() is greedy for
        // varargs); any(Object[].class) also disambiguates from the
        // update(String, PreparedStatementSetter) overload.
        when(jdbc.update(anyString(), any(Object[].class)))
                .thenThrow(new DuplicateKeyException("processed_webhook_events_pkey"));

        // Duplicate delivery returns normally → controller responds 200.
        assertThatCode(() -> service.handleWebhook(CAPTURED_BODY, sign(CAPTURED_BODY), "evt_dup"))
                .doesNotThrowAnyException();
        // No dispatch after the idempotency gate short-circuits.
        verifyNoInteractions(paymentRepository, paymentService);
    }

    @Test
    void unknownEventTypeIsAcknowledgedAndIgnored() {
        String body = """
                {"event":"payment.authorized","id":"evt_2","payload":{}}""";

        assertThatCode(() -> service.handleWebhook(body, sign(body), "evt_2"))
                .doesNotThrowAnyException();

        // Ledger insert still happens; no dispatch side effects.
        verify(jdbc).update(anyString(), eq("evt_2"), eq("payment.authorized"));
        verifyNoInteractions(paymentRepository, paymentService);
    }

    @Test
    void signedButUnparseablePayloadFailsSoRazorpayRetries() {
        String body = "{not json";

        // Authentic but unparseable → exception → rollback → 5xx (retry).
        assertThatThrownBy(() -> service.handleWebhook(body, sign(body), "evt_3"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(jdbc, paymentService);
    }

    @Test
    void failedEventWithMatchingPaymentDelegatesToMarkFailed() {
        String body = """
                {"event":"payment.failed","id":"evt_4",\
                "payload":{"payment":{"entity":{"id":"pay_2","order_id":"order_ABC123","status":"failed"}}}}""";
        Payment payment = new Payment();
        payment.setOrderId(42L);
        payment.setRazorpayOrderId(RZP_ORDER_ID);
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));

        service.handleWebhook(body, sign(body), "evt_4");

        verify(jdbc).update(anyString(), eq("evt_4"), eq("payment.failed"));
        verify(paymentService).markFailed(42L);
    }

    @Test
    void failedEventWithoutMatchingPaymentIsAcknowledgedAndIgnored() {
        String body = """
                {"event":"payment.failed","id":"evt_6",\
                "payload":{"payment":{"entity":{"id":"pay_2","order_id":"order_ABC123","status":"failed"}}}}""";
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.empty());

        service.handleWebhook(body, sign(body), "evt_6");

        verify(jdbc).update(anyString(), eq("evt_6"), eq("payment.failed"));
        verify(paymentRepository).findByRazorpayOrderId(RZP_ORDER_ID);
        verifyNoInteractions(paymentService);
    }

    @Test
    void refundProcessedEventDelegatesToMarkRefundedWithExtractedFields() {
        // Requirement 1.15: refund.processed carries the refund entity
        // (payload.refund.entity with payment_id) — resolved via
        // payments.razorpay_payment_id; amount paise → rupees.
        String body = """
                {"event":"refund.processed","id":"evt_r1",\
                "payload":{"refund":{"entity":{"id":"rfnd_1","payment_id":"pay_1","amount":150000,"status":"processed"}}}}""";
        Payment payment = new Payment();
        payment.setOrderId(42L);
        payment.setRazorpayPaymentId("pay_1");
        when(paymentRepository.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.of(payment));

        service.handleWebhook(body, sign(body), "evt_r1");

        verify(jdbc).update(anyString(), eq("evt_r1"), eq("refund.processed"));
        ArgumentCaptor<RefundInfo> info = ArgumentCaptor.forClass(RefundInfo.class);
        verify(paymentService).markRefunded(eq(42L), info.capture());
        assertThat(info.getValue().razorpayRefundId()).isEqualTo("rfnd_1");
        assertThat(info.getValue().amount()).isEqualByComparingTo("1500.00");
        assertThat(info.getValue().rawPayload()).isNotNull();
    }

    @Test
    void refundProcessedFallsBackToRefundIdWhenPaymentIdMisses() {
        // The refund id recorded at initiation (payments.razorpay_refund_id)
        // is the fallback resolution path.
        String body = """
                {"event":"refund.processed","id":"evt_r2",\
                "payload":{"refund":{"entity":{"id":"rfnd_1","payment_id":"pay_1","amount":150000,"status":"processed"}}}}""";
        Payment payment = new Payment();
        payment.setOrderId(42L);
        when(paymentRepository.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());
        when(paymentRepository.findByRazorpayRefundId("rfnd_1")).thenReturn(Optional.of(payment));

        service.handleWebhook(body, sign(body), "evt_r2");

        verify(paymentService).markRefunded(eq(42L), any(RefundInfo.class));
    }

    @Test
    void refundProcessedFallsBackToPaymentEntityOrderIdAsLastResort() {
        // Some refund webhooks also carry payload.payment.entity — when the
        // refund-specific lookups miss, resolution falls back to the standard
        // payments.razorpay_order_id path.
        String body = """
                {"event":"refund.processed","id":"evt_r4",\
                "payload":{"refund":{"entity":{"id":"rfnd_1","payment_id":"pay_1","amount":150000,"status":"processed"}},\
                "payment":{"entity":{"id":"pay_1","order_id":"order_ABC123","status":"refunded"}}}}""";
        Payment payment = new Payment();
        payment.setOrderId(42L);
        payment.setRazorpayOrderId(RZP_ORDER_ID);
        when(paymentRepository.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());
        when(paymentRepository.findByRazorpayRefundId("rfnd_1")).thenReturn(Optional.empty());
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));

        service.handleWebhook(body, sign(body), "evt_r4");

        verify(paymentService).markRefunded(eq(42L), any(RefundInfo.class));
    }

    @Test
    void refundProcessedWithoutMatchingPaymentIsAcknowledgedAndIgnored() {
        String body = """
                {"event":"refund.processed","id":"evt_r3",\
                "payload":{"refund":{"entity":{"id":"rfnd_9","payment_id":"pay_9","amount":100,"status":"processed"}}}}""";
        when(paymentRepository.findByRazorpayPaymentId("pay_9")).thenReturn(Optional.empty());
        when(paymentRepository.findByRazorpayRefundId("rfnd_9")).thenReturn(Optional.empty());

        assertThatCode(() -> service.handleWebhook(body, sign(body), "evt_r3"))
                .doesNotThrowAnyException();

        // Ledger insert still happens; alert-logged, no state change.
        verify(jdbc).update(anyString(), eq("evt_r3"), eq("refund.processed"));
        verifyNoInteractions(paymentService);
    }

    @Test
    void ledgerInsertFailurePropagatesForRetry() {
        when(jdbc.update(anyString(), any(Object[].class)))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));

        // Non-duplicate DB failure → propagate → rollback → 5xx (retry).
        assertThatThrownBy(() -> service.handleWebhook(CAPTURED_BODY, sign(CAPTURED_BODY), "evt_5"))
                .isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
        verify(paymentRepository, never()).findByRazorpayOrderId(anyString());
        verifyNoInteractions(paymentService);
    }
}
