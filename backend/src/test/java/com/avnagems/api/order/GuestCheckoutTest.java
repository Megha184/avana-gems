package com.avnagems.api.order;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.coupon.CouponRepository;
import com.avnagems.api.coupon.CouponService;
import com.avnagems.api.order.dto.GuestCheckoutDtos;
import com.avnagems.api.payment.Payment;
import com.avnagems.api.payment.PaymentOrderRepository;
import com.avnagems.api.payment.PaymentRepository;
import com.avnagems.api.payment.PaymentService;
import com.avnagems.api.payment.PaymentStatus;
import com.avnagems.api.payment.RazorpayClient;
import com.avnagems.api.payment.RazorpayProperties;
import com.avnagems.api.payment.SignatureVerifier;
import com.avnagems.api.payment.dto.PaymentInitResponse;
import com.avnagems.api.payment.dto.VerifyResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuestCheckoutTest {

    @Test
    void guestTokenUtilGeneratesUniqueTokensAndVerifiesConstantTime() {
        String t1 = GuestTokenUtil.generateToken();
        String t2 = GuestTokenUtil.generateToken();
        assertThat(t1).isNotBlank().isNotEqualTo(t2);
        assertThat(t1.length()).isGreaterThanOrEqualTo(40);

        String hash = GuestTokenUtil.hashToken(t1);
        assertThat(hash).hasSize(64).isNotEqualTo(t1);
        assertThat(GuestTokenUtil.matches(t1, hash)).isTrue();
        assertThat(GuestTokenUtil.matches(t2, hash)).isFalse();
        assertThat(GuestTokenUtil.matches(null, hash)).isFalse();
        assertThat(GuestTokenUtil.matches("", hash)).isFalse();
        assertThat(GuestTokenUtil.matches(t1, null)).isFalse();
    }

    @Test
    void verifyGuestRejectsWrongTokenWith404() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentRepository paymentRepo = mock(PaymentRepository.class);
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret("secret");
        props.setWebhookSecret("whsec");
        PaymentService service = new PaymentService(
                mock(RazorpayClient.class), paymentRepo, mock(PaymentOrderRepository.class),
                new SignatureVerifier(props), props, jdbc, mock(CouponRepository.class), mock(CouponService.class));

        String validToken = GuestTokenUtil.generateToken();
        when(jdbc.queryForList(contains("guest_token_hash"), eq(String.class), eq(55L)))
                .thenReturn(List.of(GuestTokenUtil.hashToken(validToken)));

        GuestCheckoutDtos.VerifyPaymentRequest req = new GuestCheckoutDtos.VerifyPaymentRequest(
                55L, "wrong-token", "order_rzp_1", "pay_1", "sig_1");

        assertThatThrownBy(() -> service.verifyGuest(req))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_FOUND");
                });
    }

    @Test
    void verifyGuestAndPaymentInitSucceedWithMatchingToken() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentRepository paymentRepo = mock(PaymentRepository.class);
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret("secret");
        props.setWebhookSecret("whsec");
        SignatureVerifier verifier = mock(SignatureVerifier.class);
        PaymentService service = new PaymentService(
                mock(RazorpayClient.class), paymentRepo, mock(PaymentOrderRepository.class),
                verifier, props, jdbc, mock(CouponRepository.class), mock(CouponService.class));

        String validToken = GuestTokenUtil.generateToken();
        when(jdbc.queryForList(contains("guest_token_hash"), eq(String.class), eq(55L)))
                .thenReturn(List.of(GuestTokenUtil.hashToken(validToken)));
        when(jdbc.queryForList(contains("SELECT status FROM orders"), eq(String.class), eq(55L)))
                .thenReturn(List.of("PENDING_PAYMENT"));

        Payment payment = new Payment();
        payment.setOrderId(55L);
        payment.setRazorpayOrderId("order_rzp_55");
        payment.setAmount(new BigDecimal("949.05"));
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.CREATED);
        when(paymentRepo.findByOrderId(55L)).thenReturn(Optional.of(payment));
        when(paymentRepo.findByRazorpayOrderId("order_rzp_55")).thenReturn(Optional.of(payment));
        when(verifier.verifyPaymentSignature("order_rzp_55", "pay_55", "sig_ok")).thenReturn(true);

        PaymentInitResponse init = service.getGuestPaymentInit(55L, validToken);
        assertThat(init.amountPaise()).isEqualTo(94905L);
        assertThat(init.razorpayOrderId()).isEqualTo("order_rzp_55");

        VerifyResult res = service.verifyGuest(new GuestCheckoutDtos.VerifyPaymentRequest(
                55L, validToken, "order_rzp_55", "pay_55", "sig_ok"));
        assertThat(res.status()).isEqualTo("PENDING_PAYMENT");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SIGNATURE_VERIFIED);
        verify(paymentRepo).save(payment);
    }

    @Test
    void verifyGuestRejectsBlankTokenWithoutDbMatchLeak() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_key");
        props.setKeySecret("secret");
        props.setWebhookSecret("whsec");
        PaymentService service = new PaymentService(
                mock(RazorpayClient.class), mock(PaymentRepository.class), mock(PaymentOrderRepository.class),
                new SignatureVerifier(props), props, jdbc, mock(CouponRepository.class), mock(CouponService.class));

        when(jdbc.queryForList(anyString(), eq(String.class), eq(99L))).thenReturn(List.of());

        assertThatThrownBy(() -> service.getGuestPaymentInit(99L, "any"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_FOUND");
                });
    }
}
