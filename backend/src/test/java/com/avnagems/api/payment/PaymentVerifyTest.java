package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.order.OrderStatus;
import com.avnagems.api.payment.dto.VerifyRequest;
import com.avnagems.api.payment.dto.VerifyResult;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
 * {@code POST /api/payments/verify} service logic: provisional
 * SIGNATURE_VERIFIED mark on success, PAYMENT_SIGNATURE_INVALID (400) on
 * mismatch with no state change, and 404 for unknown/cross-user orders.
 * Uses the real {@link SignatureVerifier} with a fixed secret.
 * (Requirements 1.8, 1.9)
 */
class PaymentVerifyTest {

    private static final String KEY_SECRET = "test_secret";
    private static final Long USER_ID = 7L;
    private static final Long ORDER_ID = 42L;
    private static final String RZP_ORDER_ID = "order_ABC123";
    private static final String RZP_PAYMENT_ID = "pay_XYZ789";

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentOrderRepository orderRepository = mock(PaymentOrderRepository.class);
    private final PaymentService service;

    PaymentVerifyTest() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret(KEY_SECRET);
        props.setWebhookSecret("whsec");
        service = new PaymentService(mock(RazorpayClient.class), paymentRepository,
                orderRepository, new SignatureVerifier(props), props,
                mock(org.springframework.jdbc.core.JdbcTemplate.class),
                mock(com.avnagems.api.coupon.CouponRepository.class),
                mock(com.avnagems.api.coupon.CouponService.class));
    }

    private static String signature(String orderId, String paymentId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(KEY_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(
                    mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Payment payment(PaymentStatus status) {
        Payment p = new Payment();
        p.setOrderId(ORDER_ID);
        p.setRazorpayOrderId(RZP_ORDER_ID);
        p.setAmount(new BigDecimal("1500.00"));
        p.setStatus(status);
        return p;
    }

    private static PaymentOrderRepository.OrderStatusView order(OrderStatus status) {
        return new PaymentOrderRepository.OrderStatusView() {
            @Override public Long getId() { return ORDER_ID; }
            @Override public OrderStatus getStatus() { return status; }
        };
    }

    @Test
    void validSignatureMarksPaymentVerifiedAndReturnsOrderStatus() {
        Payment payment = payment(PaymentStatus.CREATED);
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));
        when(orderRepository.findByIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(order(OrderStatus.PENDING_PAYMENT)));

        VerifyResult result = service.verify(USER_ID, new VerifyRequest(
                RZP_ORDER_ID, RZP_PAYMENT_ID, signature(RZP_ORDER_ID, RZP_PAYMENT_ID)));

        // Provisional mark + payment id recorded; order status returned as-is
        // (verification alone never yields PAID).
        assertThat(result.status()).isEqualTo("PENDING_PAYMENT");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SIGNATURE_VERIFIED);
        assertThat(payment.getRazorpayPaymentId()).isEqualTo(RZP_PAYMENT_ID);
        verify(paymentRepository).save(payment);
    }

    @Test
    void invalidSignatureThrows400AndLeavesPaymentUntouched() {
        Payment payment = payment(PaymentStatus.CREATED);
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));
        when(orderRepository.findByIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(order(OrderStatus.PENDING_PAYMENT)));

        assertThatThrownBy(() -> service.verify(USER_ID, new VerifyRequest(
                RZP_ORDER_ID, RZP_PAYMENT_ID, "deadbeef" + signature(RZP_ORDER_ID, RZP_PAYMENT_ID))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("PAYMENT_SIGNATURE_INVALID");
                });

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CREATED);
        assertThat(payment.getRazorpayPaymentId()).isNull();
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void unknownRazorpayOrderIdIsNotFound() {
        when(paymentRepository.findByRazorpayOrderId("order_unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify(USER_ID, new VerifyRequest(
                "order_unknown", RZP_PAYMENT_ID, "sig")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_FOUND");
                });
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void crossUserOrderIsNotFound() {
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID))
                .thenReturn(Optional.of(payment(PaymentStatus.CREATED)));
        when(orderRepository.findByIdAndUserId(ORDER_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify(USER_ID, new VerifyRequest(
                RZP_ORDER_ID, RZP_PAYMENT_ID, signature(RZP_ORDER_ID, RZP_PAYMENT_ID))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_FOUND");
                });
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void capturedPaymentIsNotDowngradedAndPaidStatusIsReturned() {
        // Webhook won the race: payment CAPTURED, order already PAID.
        Payment payment = payment(PaymentStatus.CAPTURED);
        payment.setRazorpayPaymentId(RZP_PAYMENT_ID);
        when(paymentRepository.findByRazorpayOrderId(RZP_ORDER_ID)).thenReturn(Optional.of(payment));
        when(orderRepository.findByIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(order(OrderStatus.PAID)));

        VerifyResult result = service.verify(USER_ID, new VerifyRequest(
                RZP_ORDER_ID, RZP_PAYMENT_ID, signature(RZP_ORDER_ID, RZP_PAYMENT_ID)));

        assertThat(result.status()).isEqualTo("PAID");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        verify(paymentRepository, never()).save(any());
    }
}
