package com.avnagems.api.payment;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Razorpay payment configuration bound from {@code avna.payment.*}.
 *
 * <p>The key id, key secret, and webhook secret are sourced from environment-specific
 * configuration. Startup fails fast with a validation error naming the missing property
 * when any of them is blank, so the API never serves requests with an unusable payment
 * configuration.</p>
 *
 * <p>Only {@link #getKeyId() keyId} (the public key id) may ever be exposed to clients;
 * the key secret and webhook secret stay backend-only.</p>
 */
@Component
@Validated
@ConfigurationProperties(prefix = "avna.payment")
public class RazorpayProperties {

    /** Public Razorpay key id — the only value that may be exposed to clients. */
    @NotBlank(message = "avna.payment.key-id must not be blank")
    private String keyId;

    /** Razorpay key secret — backend-only, never exposed to clients. */
    @NotBlank(message = "avna.payment.key-secret must not be blank")
    private String keySecret;

    /** Razorpay webhook signing secret — backend-only, never exposed to clients. */
    @NotBlank(message = "avna.payment.webhook-secret must not be blank")
    private String webhookSecret;

    /** Minutes a PENDING_PAYMENT order may age before the expiry job transitions it to EXPIRED. */
    private long pendingTtlMin = 30;

    /** Fixed delay (ms) between pending-payment expiry job scans. */
    private long expiryScanMs = 300_000;

    /** Fixed delay (ms) between payment reconciliation poll scans. */
    private long reconcileScanMs = 120_000;

    /** Minimum age (seconds) of a pending payment before the reconciliation poll considers it. */
    private long reconcileMinAgeSec = 90;

    /** Fixed delay (ms) between pending-refund reconciliation scans. */
    private long reconcileRefundScanMs = 300_000;

    public String getKeyId() { return keyId; }
    public void setKeyId(String keyId) { this.keyId = keyId; }
    public String getKeySecret() { return keySecret; }
    public void setKeySecret(String keySecret) { this.keySecret = keySecret; }
    public String getWebhookSecret() { return webhookSecret; }
    public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
    public long getPendingTtlMin() { return pendingTtlMin; }
    public void setPendingTtlMin(long pendingTtlMin) { this.pendingTtlMin = pendingTtlMin; }
    public long getExpiryScanMs() { return expiryScanMs; }
    public void setExpiryScanMs(long expiryScanMs) { this.expiryScanMs = expiryScanMs; }
    public long getReconcileScanMs() { return reconcileScanMs; }
    public void setReconcileScanMs(long reconcileScanMs) { this.reconcileScanMs = reconcileScanMs; }
    public long getReconcileMinAgeSec() { return reconcileMinAgeSec; }
    public void setReconcileMinAgeSec(long reconcileMinAgeSec) { this.reconcileMinAgeSec = reconcileMinAgeSec; }
    public long getReconcileRefundScanMs() { return reconcileRefundScanMs; }
    public void setReconcileRefundScanMs(long reconcileRefundScanMs) { this.reconcileRefundScanMs = reconcileRefundScanMs; }
}
