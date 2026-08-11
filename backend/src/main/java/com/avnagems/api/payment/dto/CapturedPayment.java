package com.avnagems.api.payment.dto;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * The captured-payment facts carried into the shared confirmation core
 * ({@code PaymentService.confirmPaid}, LLD-3) by whichever path observed the
 * capture first — the webhook handler or the reconciliation poll (LLD-8).
 *
 * @param razorpayPaymentId the Razorpay payment id ({@code pay_...}); may be
 *                          null when the source payload lacked it
 * @param method            payment method reported by Razorpay
 *                          (upi|card|netbanking); may be null
 * @param rawPayload        the raw source payload (webhook event body or
 *                          status-fetch response) persisted onto
 *                          {@code payments.raw_payload}; may be null
 */
public record CapturedPayment(String razorpayPaymentId, String method, JsonNode rawPayload) {
}
