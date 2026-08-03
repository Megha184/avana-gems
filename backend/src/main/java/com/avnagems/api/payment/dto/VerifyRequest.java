package com.avnagems.api.payment.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of {@code POST /api/payments/verify} — the browser-callback triple
 * Razorpay hands the client after checkout completes.
 */
public record VerifyRequest(
        @NotBlank String razorpayOrderId,
        @NotBlank String razorpayPaymentId,
        @NotBlank String razorpaySignature) {
}
