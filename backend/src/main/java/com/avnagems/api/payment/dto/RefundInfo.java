package com.avnagems.api.payment.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;

/**
 * The processed-refund facts carried into the shared refund-recording core
 * ({@code PaymentService.markRefunded}) by whichever path observed the
 * processed refund first — the {@code refund.processed} webhook handler or
 * the pending-refund reconciliation poll (mirrors {@link CapturedPayment}
 * for the confirmation core).
 *
 * @param razorpayRefundId the Razorpay refund id ({@code rfnd_...}); may be
 *                         null when the source payload lacked it
 * @param amount           refunded amount in rupees (paise ÷ 100 from the
 *                         Razorpay entity); may be null
 * @param rawPayload       the raw source payload (webhook event body or
 *                         refund status-fetch response) persisted onto
 *                         {@code payments.raw_payload}; may be null
 */
public record RefundInfo(String razorpayRefundId, BigDecimal amount, JsonNode rawPayload) {
}
