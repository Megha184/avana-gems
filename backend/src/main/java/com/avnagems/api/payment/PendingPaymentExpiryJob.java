package com.avnagems.api.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduled job that expires stale unpaid ONLINE orders (design LLD-7).
 *
 * <p>Every {@code avna.payment.expiry-scan-ms} milliseconds (default 5 minutes) a single
 * set-based, status-guarded UPDATE transitions all {@code PENDING_PAYMENT} orders older
 * than {@code avna.payment.pending-ttl-min} minutes (default 30) to {@code EXPIRED}.</p>
 *
 * <p>The status predicate makes the sweep safe under concurrent webhook or reconciliation
 * poll confirmations: whichever writer commits first makes the other's predicate false
 * (first-writer-wins), so an order confirmed while the sweep runs is never expired, and an
 * expired order is never auto-confirmed by a late webhook or poll.</p>
 *
 * <p>No stock is released here — stock is never decremented for unpaid ONLINE orders, so
 * {@code EXPIRED} orders always have {@code stock_decremented = FALSE} (P10).</p>
 */
@Component
public class PendingPaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PendingPaymentExpiryJob.class);

    private final JdbcTemplate jdbc;
    private final RazorpayProperties props;

    public PendingPaymentExpiryJob(JdbcTemplate jdbc, RazorpayProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    /**
     * Transitions stale {@code PENDING_PAYMENT} orders to {@code EXPIRED} in one guarded,
     * set-based UPDATE. Orders confirmed by a concurrent webhook or poll no longer match
     * the status predicate and are untouched.
     */
    @Scheduled(fixedDelayString = "${avna.payment.expiry-scan-ms:300000}")
    @Transactional
    public void expireStalePendingOrders() {
        // Set-based guarded UPDATE — safe under concurrent webhook confirmation:
        // a webhook that wins first makes the status predicate false here, and vice versa.
        int n = jdbc.update("""
            UPDATE orders SET status = 'EXPIRED'
            WHERE status = 'PENDING_PAYMENT'
              AND created_at < now() - make_interval(mins => ?)""",
            Math.toIntExact(props.getPendingTtlMin()));    // default 30
        if (n > 0) {
            log.info("expired {} stale pending orders", n);
        }
        // NO stock to release: stock is never decremented for unpaid ONLINE orders.
    }
}
