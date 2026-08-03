package com.avnagems.api.payment.dto;

/**
 * Response of {@code POST /api/payments/verify}: the <b>order's current
 * status</b> (e.g. {@code PENDING_PAYMENT}, or {@code PAID} if the webhook
 * already confirmed). Signature verification alone never transitions the
 * order to PAID — the webhook/reconciliation poll is the source of truth.
 */
public record VerifyResult(String status) {
}
