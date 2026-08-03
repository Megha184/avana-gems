# Implementation Plan: Avna Gems v1 Completion

## Overview

Complete Avna Gems v1 from the Phase 1–4 foundation: Razorpay ONLINE payments, buy-now checkout, coupons, verified-purchase reviews, content blocks, GST invoicing, the React admin panel, reports, the completed order status machine, and deployment hardening. Backend work is Java Spring Boot (`backend/`, base package `com.avnagems.api`, Maven, Flyway forward-only from V4, Testcontainers `*IT`, jqwik for property tests). Frontend work is React 19 + Vite + TypeScript with vitest/RTL (globals OFF). Tasks build bottom-up: migrations → state machine → pricing/coupons → payments/webhooks → checkout flows → admin/reporting surfaces → frontend → deployment config.

## Tasks

- [x] 1. Database migrations and entity foundation
  - [x] 1.1 Write `V4__create_payments.sql` migration
    - Create `payments` table (razorpay_order_id unique, razorpay_payment_id unique, status, amount NUMERIC(10,2), refund fields, raw_payload JSONB) and `processed_webhook_events` idempotency ledger with `event_id` primary key
    - Add `paid_at TIMESTAMPTZ` and `stock_decremented BOOLEAN NOT NULL DEFAULT FALSE` columns to `orders`
    - _Requirements: 1.7, 1.10, 1.17, 10.3_

  - [x] 1.2 Write `V5__order_status_and_coupons.sql` migration
    - Create `coupons` table with code unique, type/value/pct-range CHECK constraints, min_order, valid_from/valid_to, usage_limit, used_count, active, and `idx_coupons_active_code`
    - Add `coupon_id`, `coupon_code`, `coupon_discount NUMERIC(10,2) NOT NULL DEFAULT 0` columns to `orders`
    - _Requirements: 3.2, 3.11, 10.3_

  - [x] 1.3 Write `V6__create_reviews.sql` migration
    - Create `reviews` table with rating CHECK (1–5), status CHECK (PENDING/APPROVED/REJECTED), `moderated_at`, unique constraint on `(user_id, product_id, order_id)`, and `idx_reviews_product_status`
    - _Requirements: 4.5, 4.6, 10.3_

  - [x] 1.4 Write `V7__create_content_blocks.sql` migration
    - Create `content_blocks` table with unique `block_key`, type CHECK (TRUST_STRIP/TESTIMONIAL/FAQ/RICH_TEXT), JSONB payload, sort_order, active flag, and `idx_content_active_type_sort`
    - _Requirements: 5.1, 10.3_

  - [x] 1.5 Write `V8__order_admin_fields.sql` migration
    - Add `tracking_ref VARCHAR(120)`, `courier VARCHAR(120)`, `cod_settled_at`, `cancelled_at`, `refunded_at`, `rto_at` audit columns to `orders`
    - _Requirements: 9.3, 9.8, 10.3_

  - [ ]* 1.6 Write schema integration tests for V4–V8
    - One `*IT` per migration mirroring the existing `OrderSchemaIT` pattern, asserting tables, columns, constraints, and indexes exist after Flyway startup
    - _Requirements: 10.3, 10.7_

- [x] 2. Complete the order status machine
  - [x] 2.1 Implement `OrderStateMachine` and extend `OrderStatus`
    - Add `PAYMENT_FAILED`, `EXPIRED`, `RTO_RETURNED` enum values (no migration needed — status is VARCHAR)
    - Implement `canTransition(from, to)` and `assertTransition(from, to)` in `com.avnagems.api.order.OrderStateMachine`, encoding exactly the design's transition rules table; illegal pairs throw `ApiException(422, "INVALID_STATUS_TRANSITION")`
    - _Requirements: 9.1, 9.2_

  - [ ]* 2.2 Write property test for state machine soundness
    - **Property 5: State machine soundness** — jqwik exhaustive matrix over all status pairs; `canTransition` matches the transition rules table exactly, every other pair rejected with `INVALID_STATUS_TRANSITION`
    - **Validates: Requirements 9.1, 9.2**

- [x] 3. Extend the pricing engine with coupons
  - [x] 3.1 Extend `OrderPricingService` with the coupon term
    - Compute `PriceBreakdown(subtotal, couponDiscount, prepaidDiscount, codFee, gstAmount, total)` per LLD-1: coupon discount subtracted from subtotal FIRST, prepaid discount percentage applied to the couponed base, COD fee added for COD mode; every field NUMERIC(10,2) HALF_UP
    - Prepaid_Discount is zero for COD; COD_Fee is zero for ONLINE; FLAT coupon clamped to subtotal so the couponed base is never negative
    - _Requirements: 1.1, 3.1, 3.3, 3.4_

  - [ ]* 3.2 Write property test for the order total formula
    - **Property 1: Order total formula invariant** — jqwik generators for carts (1–20 lines, prices 0.01–99999.99, qty 1–10), PERCENT/FLAT coupons or none, both modes; assert `total = subtotal − couponDiscount − prepaidDiscount + codFee` at 2dp, `0 ≤ couponDiscount ≤ subtotal`, `codFee = 0` for ONLINE, `prepaidDiscount = 0` for COD, `total ≥ 0`, coupon computed from subtotal not the prepaid-discounted base
    - **Validates: Requirements 1.1, 3.1, 3.3, 3.4**

  - [ ]* 3.3 Write unit tests for pricing math
    - Table-driven `OrderPricingServiceTest` cases: PERCENT and FLAT coupons, coupon > subtotal clamping, coupon-before-prepaid ordering, COD fee addition, 2dp HALF_UP rounding edges (`.005` cases)
    - _Requirements: 1.1, 3.1, 3.3, 3.4_

- [x] 4. Implement the coupon module
  - [x] 4.1 Create `Coupon` entity, repository, and `CouponService.evaluate`
    - Normalize codes to uppercase before lookup; reject codes not matching `^[A-Z0-9_-]{3,40}$` with `COUPON_INVALID` (400) without lookup
    - Evaluate applicability: unknown/inactive → `COUPON_INVALID` (400); outside inclusive `[valid_from, valid_to]` UTC window (null = open-ended) → `COUPON_EXPIRED` (422); `subtotal < min_order` → `COUPON_MIN_ORDER` (422); exhausted → `COUPON_EXHAUSTED` (422)
    - `evaluate` is side-effect free — never modifies `used_count`, including for quotes against exhausted coupons
    - _Requirements: 3.3, 3.4, 3.5, 3.6, 3.7, 3.8, 3.10_

  - [x] 4.2 Implement `CouponService.redeem` with an atomic guarded update
    - Single guarded `UPDATE coupons SET used_count = used_count + 1 WHERE id = ? AND (usage_limit IS NULL OR used_count < usage_limit)` — increments exactly once per confirmed order, never exceeding `usage_limit`
    - Zero-row match at COD placement → `COUPON_EXHAUSTED` (422) and the order transaction rolls back atomically (no order, lines, or stock changes persist)
    - Zero-row match at the ONLINE PAID transition → flag the order for admin review without failing the webhook
    - _Requirements: 3.2, 3.9, 3.15_

  - [ ]* 4.3 Write property test for the coupon usage bound
    - **Property 4: Coupon usage bound** — jqwik-driven `CouponRedemptionRaceIT` over Testcontainers: for `usage_limit L ≥ 1` and `N ≥ L` concurrent redemptions, exactly L succeed and `used_count = L` finally; quotes never increment
    - **Validates: Requirements 3.2, 3.9, 3.10**

  - [ ]* 4.4 Write unit tests for coupon evaluation
    - `CouponServiceTest`: validity windows with open-ended nulls, min-order boundary (`subtotal == min_order` passes), exhaustion boundary, PERCENT/FLAT discount math, code normalization, pattern rejection
    - _Requirements: 3.3, 3.4, 3.5, 3.6, 3.7, 3.8_

  - [x] 4.5 Implement admin coupon CRUD endpoints
    - `/api/admin/coupons` create, list, update, deactivate with write validation: PERCENT value in [0,100], non-negative values, non-negative `min_order`/`usage_limit`, `valid_from ≤ valid_to`; failures → 400 naming the failing field, persisting nothing
    - Duplicate normalized code on another coupon → conflict error, persisting nothing
    - _Requirements: 3.11, 3.12, 3.13_

- [~] 5. Checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 6. Payment module foundation
  - [x] 6.1 Create `RazorpayProperties` with startup validation
    - Bind `avna.payment.*` (`key-id`, `key-secret`, `webhook-secret`, `pending-ttl-min` default 30, `expiry-scan-ms` default 300000, `reconcile-scan-ms` default 120000, `reconcile-min-age-sec` default 90, `reconcile-refund-scan-ms` default 300000); fail application startup with a validation error naming the missing property when key id, key secret, or webhook secret is blank
    - Only the public key id is ever exposed to clients; secrets stay backend-only
    - _Requirements: 1.19, 1.20, 10.6_

  - [x] 6.2 Implement `RazorpayClient` REST wrapper
    - Thin Spring `RestClient` wrapper over the Razorpay Orders and Refunds APIs — the only class that talks to Razorpay; mockable in ITs
    - Retry with exponential backoff (3 attempts, initial delay 1s, doubling); exhausted order-creation retries surface `PAYMENT_INIT_FAILED` (502)
    - Add status-fetch methods for the reconciliation poll: `fetchPaymentsForOrder(razorpayOrderId)` (GET `/orders/{id}/payments`) and `fetchRefund(razorpayRefundId)` (GET `/refunds/{id}`) — no retry within a cycle for status-fetch calls; a failed fetch is logged and retried on the next scan cycle
    - _Requirements: 1.16, 1.22, 1.25, 9.11_

  - [x] 6.3 Implement `SignatureVerifier`
    - `verifyPaymentSignature`: HMAC-SHA256 of `razorpayOrderId + "|" + razorpayPaymentId` against the key secret; `verifyWebhookSignature`: HMAC-SHA256 of the exact raw request body against the webhook secret
    - Constant-time comparison via `MessageDigest.isEqual`; null/malformed inputs return false, never throw; pure — no state read or written
    - _Requirements: 1.5, 1.8_

  - [ ]* 6.4 Write unit tests for `SignatureVerifier`
    - Known test vectors (fixed secret + sample ids → precomputed HMAC); tamper cases: flipped hex char, wrong secret, empty signature, null inputs
    - _Requirements: 1.5, 1.8, 1.9_

  - [x] 6.5 Create `Payment` entity and `PaymentService.initForOrder`
    - Create the Razorpay order for the total in paise, persist exactly one `payments` row with status CREATED linked to the Razorpay order id, return `PaymentInitResponse(orderId, razorpayOrderId, keyId, amountPaise, currency)`
    - On Razorpay API failure after retries: `PAYMENT_INIT_FAILED` (502) while retaining the local PENDING_PAYMENT order for re-initiation
    - _Requirements: 1.7, 1.16_

  - [x] 6.6 Implement `POST /api/payments/verify`
    - Verify the payment signature; on success mark the payment SIGNATURE_VERIFIED (provisional) and return 200 with the order's current status — verification alone never transitions the order to PAID
    - Signature mismatch → `PAYMENT_SIGNATURE_INVALID` (400), order left unconfirmed; webhook remains the source of truth
    - _Requirements: 1.8, 1.9_

- [ ] 7. Webhook processing and payment lifecycle
  - [x] 7.1 Implement the webhook endpoint with signature-first idempotent processing
    - `POST /api/payments/webhook` receives the raw body; verify the webhook signature before any payload parsing or state change; invalid signature → `WEBHOOK_SIGNATURE_INVALID` (400), logged and alerted, with zero changes to `orders`, `payments`, `product_variants`, `coupons`, or `processed_webhook_events`
    - Record the event id in `processed_webhook_events` via single-row insert inside the processing transaction; duplicate event id → HTTP 200 no-op
    - Return 200 only after durable commit; any pre-commit failure rolls back everything including the ledger insert and returns 5xx so Razorpay retries
    - _Requirements: 1.5, 1.10, 1.11, 1.12_

  - [x] 7.2 Implement the PENDING_PAYMENT → PAID confirmation with exactly-once stock decrement
    - On `payment.captured`/`order.paid`: status-guarded update from PENDING_PAYMENT only to PAID (an order in PAYMENT_FAILED never transitions to PAID); set `paid_at`; flip `stock_decremented` false→true in a guarded update as the exactly-once gate; perform per-line decrements only when the flag-flip affected a row
    - Per-row stock guard (`WHERE stock_qty >= ?`) so `stock_qty` never goes negative; a zero-row line decrement persists a needs-manual-review indicator on the order (visible to admins) and processing continues, returning 200
    - Redeem the coupon exactly once within the same transaction (zero-row redemption flags for admin review per task 4.2); enqueue the order confirmation notification exactly once
    - Expose this logic as the SHARED confirmation core (`PaymentService.confirmPaid` / `markFailed`, LLD-8) — the reconciliation poll (task 7.10) invokes these same methods, so the guarded transition and `stock_decremented` gate give first-writer-wins semantics between the webhook and poll paths
    - _Requirements: 1.2, 1.3, 1.17, 1.23, 3.2, 3.15_

  - [ ]* 7.3 Write property test for exactly-once stock decrement
    - **Property 2 (extended to webhook/poll interleavings): Exactly-once stock decrement under duplicate/out-of-order events** — jqwik-driven IT (`p2_stockDecrementedExactlyOnce`): any sequence from {verify, webhook(E1), webhook(E1) again, webhook(E2 same payment), reconciliation poll observing captured} in any order/multiplicity → each line decremented exactly `qty` once PAID, never 0 for a PAID order, never 2×; generators draw confirmation steps from both the webhook and poll alphabets
    - **Validates: Requirements 1.2, 1.10, 1.23**

  - [ ]* 7.4 Write property test for the stock guard under concurrency
    - **Property 3: Stock never negative under concurrent confirmations** — jqwik-driven `ConcurrentStockIT`: for starting stock S ≥ 0 and concurrent confirmations q_i, final stock = S − Σ(successful q_i) ≥ 0; crossings fail the row guard and are flagged, never applied partially
    - **Validates: Requirements 1.3**

  - [ ]* 7.5 Write property test for bad webhook signatures
    - **Property 9: Bad webhook signature is inert** — any payload (including well-formed `payment.captured` for a real pending order) with any wrong signature → 400 and no row changes in `orders`, `payments`, `product_variants`, `coupons`, `processed_webhook_events`
    - **Validates: Requirements 1.5, 1.12**

  - [x] 7.6 Handle `payment.failed` and late-confirmation reconciliation
    - `payment.failed` for a PENDING_PAYMENT order → status-guarded transition to PAYMENT_FAILED
    - Payment-confirming webhook for an order already EXPIRED → log for manual reconciliation without transitioning to PAID
    - _Requirements: 1.13, 1.18_

  - [x] 7.7 Implement `PendingPaymentExpiryJob`
    - `@Scheduled(fixedDelayString = "${avna.payment.expiry-scan-ms:300000}")` (≤ 5 min interval): transition PENDING_PAYMENT orders older than the pending TTL (default 30 min) to EXPIRED via status-guarded updates; stock untouched (never decremented for unpaid ONLINE orders)
    - _Requirements: 1.6_

  - [ ]* 7.8 Write property test for expiry stock neutrality
    - **Property 10: EXPIRED implies no stock movement** — jqwik-driven `ExpiryJobIT`: for any interleaving of expiry job and payment confirmations, every EXPIRED order has `stock_decremented = FALSE` and variant stock as if the order never existed; no order is both EXPIRED and PAID
    - **Validates: Requirements 1.6**

  - [x] 7.9 Implement refund initiation and `refund.processed` handling
    - Admin refund on PAID/DELIVERED with a captured payment → Razorpay Refunds API call, refund intent recorded on the payment, HTTP 202
    - Wrong status or amount exceeding captured-minus-refunded → `REFUND_NOT_ALLOWED` (409), order and payment unchanged
    - `refund.processed` webhook → idempotent transition to REFUNDED, refund id and amount recorded on the payment
    - _Requirements: 1.14, 1.15, 1.21_

  - [-] 7.10 Implement `PaymentReconciliationJob` polling fallback
    - `@Scheduled(fixedDelayString = "${avna.payment.reconcile-scan-ms:120000}")` `reconcilePendingPayments`: candidates are PENDING_PAYMENT orders whose payment is CREATED or SIGNATURE_VERIFIED and older than `reconcile-min-age-sec` (default 90); process each candidate in its own transaction via `RazorpayClient.fetchPaymentsForOrder`
    - Captured payment observed → `PaymentService.confirmPaid` (same shared confirmation core as the webhook, task 7.2); all fetched payments failed → `markFailed`; still authorized/pending → no-op until the next cycle; a status-fetch failure is logged and the order retried next cycle with no order or payment rows changed and no error surfaced to any client
    - `@Scheduled(fixedDelayString = "${avna.payment.reconcile-refund-scan-ms:300000}")` `reconcilePendingRefunds`: payments in REFUND_PENDING with a recorded `razorpay_refund_id` → `RazorpayClient.fetchRefund`; refund reported processed → `PaymentService.markRefunded` idempotently
    - A poll observing a captured payment for an order already EXPIRED → no transition, logged for manual reconciliation
    - _Requirements: 1.18, 1.22, 1.23, 1.24, 1.25, 1.26_

  - [ ]* 7.11 Write property test for webhook/poll path equivalence
    - **Property 11: Webhook/poll path equivalence** — jqwik-driven IT: webhook-only, poll-only, poll-then-webhook, webhook-then-poll, and concurrent interleavings all yield identical final DB state (order status, `paid_at`, payment status, stock, coupon `used_count`); also extend the P2 generators (task 7.3) to draw confirmation steps from both the webhook and poll alphabets
    - Add `PaymentReconciliationIT` covering: poll-only confirmation, all-failed → PAYMENT_FAILED, fetch exception → untouched/retried next cycle, EXPIRED order → logged no-op, refund reconciliation → REFUNDED
    - **Validates: Requirements 1.2, 1.22, 1.23, 1.24, 1.25, 1.26**

  - [~] 7.12 Align `PaymentService.confirmPaid` with the PENDING_PAYMENT-only guard
    - Change the guarded status update in `PaymentService.confirmPaid` from `WHERE ... status IN ('PENDING_PAYMENT', 'PAYMENT_FAILED')` to `WHERE ... status = 'PENDING_PAYMENT'`, matching the design's transition rules table and LLD-3 (PAYMENT_FAILED must never transition to PAID)
    - Update the `confirmPaid` and `markFailed` javadoc that describes accepting a PAYMENT_FAILED order status, and rework `PaymentConfirmationTest` cases that exercise the PAYMENT_FAILED → PAID retry path so they assert the transition is rejected (zero-row confirmation logged, no stock/coupon side effects)
    - _Requirements: 1.2, 9.1_

- [ ] 8. Checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 9. Online checkout and buy-now in Order_Service
  - [x] 9.1 Refactor `placeCod` into `placeOrder` supporting ONLINE mode and coupons
    - ONLINE: persist the order as PENDING_PAYMENT without decrementing stock, then call `PaymentService.initForOrder`; return order id + payment init fields. COD behaviour preserved (confirm + guarded stock decrement + coupon redeem in the placement transaction)
    - Every persisted money field computed exclusively from catalog data and server config read in the same transaction — client price values ignored; at most one coupon code per order/quote, more than one → 400
    - Wire the optional `couponCode` into `PlaceOrderRequest` and the `/api/checkout/quote` endpoint (quote evaluates without redeeming)
    - _Requirements: 1.1, 1.4, 1.7, 3.1, 3.9, 3.10, 3.14_

  - [x] 9.2 Implement `placeBuyNow` for single-variant checkout
    - `POST /api/orders/buy-now` with `BuyNowRequest(variantId, qty, addressId, paymentMode, couponCode)`: single-line order priced by the same Pricing_Engine rules, server-authoritative
    - COD → COD_CONFIRMED + guarded stock decrement in the placement transaction; ONLINE → PENDING_PAYMENT + Razorpay init, identical to cart flow; cart contents untouched either way
    - Rejections with `{code, message}` and no order created: missing/inactive variant or qty < 1; insufficient stock (stock unchanged); address missing or not owned by the customer; coupon unknown or inapplicable
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 2.7, 2.8_

  - [ ]* 9.3 Write property test for server-authoritative pricing
    - **Property 8: Server-authoritative pricing** — jqwik: for any client payload carrying arbitrary price fields alongside `{variantId, qty}` (cart and buy-now), persisted `unit_selling_price`, `subtotal`, and `total` depend only on catalog data and config; mutating client-supplied prices never changes any persisted money field
    - **Validates: Requirements 1.4, 2.1**

  - [ ]* 9.4 Write end-to-end payment flow integration tests
    - `PaymentFlowIT`: place ONLINE order (mock `RazorpayClient` bean) → signed verify → signed simulated `payment.captured` → order PAID, stock decremented, coupon redeemed, payment CAPTURED
    - `WebhookIdempotencyIT`: same signed event twice → one effect; verify-then-webhook and webhook-then-verify → identical final state; `payment.failed` and `refund.processed` paths
    - _Requirements: 1.2, 1.7, 1.8, 1.10, 1.13, 1.15, 3.2_

  - [ ]* 9.5 Write unit tests for buy-now validation
    - Rejection paths: inactive variant, qty < 1, insufficient stock, foreign address, invalid coupon; cart untouched on success and failure
    - _Requirements: 2.4, 2.5, 2.6, 2.7, 2.8_

- [ ] 10. Checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 11. Admin order management and transition side effects
  - [ ] 11.1 Implement admin transition orchestration in `OrderService.transition`
    - Every transition guarded by `OrderStateMachine.assertTransition` plus a status-guarded UPDATE so concurrent requests apply at most once (loser gets `INVALID_STATUS_TRANSITION` 422); side effects (stock restore, refund initiation, audit timestamps) applied at most once
    - FULFILLED → SHIPPED requires non-blank tracking ref and courier, each ≤ 120 chars, persisted on the order; violations → 400 with order unchanged
    - Cancel COD_CONFIRMED → restore stock exactly once; cancel/refund PAID or cancel FULFILLED ONLINE → Razorpay refund via Payment_Service + restore stock exactly once (refund failure after 3 retries → 502 with status and stock unchanged); SHIPPED COD → RTO_RETURNED restores stock and stamps `rto_at`; DELIVERED COD → COD_SETTLED stamps `cod_settled_at`
    - Stamp `cancelled_at` / `refunded_at` / `rto_at` / `cod_settled_at` at transition completion
    - _Requirements: 9.2, 9.3, 9.4, 9.5, 9.6, 9.7, 9.8, 9.10, 9.11, 9.12_

  - [ ] 11.2 Implement `AdminOrderController`
    - `/api/admin/orders`: paginated list filterable by status and payment method (default page size 20, max 100), detail by id, `POST /{id}/transition`, `POST /{id}/refund`
    - Expose legal next transitions for the current status in the detail response so the Admin_Panel can render only valid controls
    - _Requirements: 9.9, 7.3, 7.5_

  - [ ]* 11.3 Write admin transition integration tests
    - `AdminOrderTransitionIT`: every legal admin transition with its side effects (SHIPPED requires tracking_ref, CANCELLED restores stock, COD_SETTLED stamps `cod_settled_at`); illegal transitions → 422; concurrent double-transition applies once
    - _Requirements: 9.1, 9.2, 9.3, 9.4, 9.7, 9.12_

- [x] 12. Reviews module
  - [x] 12.1 Create `Review` entity and `ReviewService.create` with the verified-purchase guard
    - Create PENDING reviews only when the user owns an order in DELIVERED or COD_SETTLED containing a variant of the product; otherwise `REVIEW_NOT_ELIGIBLE` (403), no record
    - Duplicate (user, product, order) → `REVIEW_DUPLICATE` (409) backed by the DB unique constraint; rating must be an integer 1–5 and body ≤ 2000 chars, violations → 400, no record
    - _Requirements: 4.3, 4.4, 4.5, 4.6, 4.7_

  - [x] 12.2 Implement public review listing and reviewable items
    - `GET /api/products/{slug}/reviews`: APPROVED reviews only, newest first, unauthenticated
    - Authenticated reviewable-items endpoint: order items from the customer's DELIVERED/COD_SETTLED orders not yet reviewed
    - _Requirements: 4.8, 4.9_

  - [x] 12.3 Implement moderation and `ProductRatingRecalculator`
    - Admin moderation queue filterable by status, paginated (default 20, max 100); moderate transitions PENDING → APPROVED/REJECTED with `moderated_at`
    - Recalculator recomputes `review_count` (count of APPROVED) and `avg_rating` (mean HALF_UP to 1dp, 0.0 when none) within the same transaction as the moderation decision
    - _Requirements: 4.1, 4.2, 4.10_

  - [ ]* 12.4 Write property test for rating aggregate consistency
    - **Property 6: Rating aggregate consistency** — jqwik: after any sequence of review creations and moderation decisions, `review_count` equals the APPROVED count and `avg_rating` equals their mean rounded HALF_UP to 1dp (0.0 when none)
    - **Validates: Requirements 4.1, 4.2**

  - [ ]* 12.5 Write review moderation integration tests
    - `ReviewModerationIT`: verified-purchase guard (403 pre-delivery), duplicate (409), approve/reject → aggregate recompute, public listing shows APPROVED only
    - _Requirements: 4.3, 4.4, 4.5, 4.8_

- [x] 13. Content blocks module
  - [x] 13.1 Create `ContentBlock` entity and the public published endpoint
    - `GET /api/content/**` unauthenticated: only active blocks, grouped by type, ordered by ascending sort order with ties broken by block key; empty collection with 200 when none exist
    - _Requirements: 5.1, 5.2_

  - [x] 13.2 Implement admin content CRUD with payload validation
    - Admin endpoints: list all (including inactive), upsert by block key (create when absent, replace payload/sort order/active when present), delete (missing key → 404)
    - Per-type payload validation before persisting: TRUST_STRIP items with non-empty icon+label; TESTIMONIAL with non-empty author+quote and integer rating 1–5; FAQ with non-empty question+answer; RICH_TEXT stripped of script elements, iframes, and event-handler attributes; failures → 400 with no changes
    - _Requirements: 5.3, 5.4, 5.6, 5.7_

  - [ ]* 13.3 Write unit tests for content payload validation
    - Each block type's accept/reject cases, including RICH_TEXT sanitization of scripts, iframes, and on* attributes
    - _Requirements: 5.3, 5.6_

- [x] 14. GST invoicing
  - [x] 14.1 Implement `InvoiceService.renderPdf` with the GST backout
    - OpenPDF rendering: order number, invoice date, business GSTIN and legal name from `avna.invoice.*` config, line items (description, qty, gross, GST rate, GST amount), GST breakout, totals
    - Per-line GST = `gross − gross ÷ (1 + rate ÷ 100)` HALF_UP 2dp using the rate stored on the order line at creation; invoice GST total = sum of per-line GST; invoice total = stored order total; repeated downloads produce identical monetary values
    - _Requirements: 6.1, 6.2, 6.3, 6.8_

  - [x] 14.2 Implement `InvoiceController` with ownership authorization
    - `GET /api/orders/{id}/invoice`: PDF for a Confirmed_Order owned by the requester; ADMIN role may download any Confirmed_Order
    - Owned but unconfirmed → `INVOICE_NOT_AVAILABLE` (409); missing or another user's order → `ORDER_NOT_FOUND` (404, no existence disclosure); unauthenticated → 401 without disclosure
    - _Requirements: 6.3, 6.4, 6.5, 6.6, 6.7_

  - [ ]* 14.3 Write property test for the GST component
    - **Property 7: GST is a component, never an addition** — jqwik: for any gross g > 0 and rate r > 0, `inclusiveGstComponent(g, r) = g − g/(1 + r/100)` HALF_UP 2dp; `0 < gst < g`; order total invariant under GST computation
    - **Validates: Requirements 6.1, 6.2**

  - [ ]* 14.4 Write invoice authorization integration tests
    - `InvoiceAuthzIT`: owner downloads own invoice (200, PDF bytes); another user's order → 404; unconfirmed → 409; unauthenticated → 401; admin downloads any confirmed order
    - _Requirements: 6.4, 6.5, 6.6, 6.7_

- [x] 15. Reports and analytics
  - [x] 15.1 Implement `ReportService` queries
    - Sales totals: order count, revenue (sum of GST-inclusive totals), GST total, AOV (revenue ÷ count, HALF_UP 2dp, 0.00 for zero orders) over Revenue_Recognized_Orders
    - Revenue over time: exactly one point per period (day/week/month) in range, 0.00 for empty periods; best sellers ranked by quantity or revenue with limit 1–100; COD-vs-prepaid split with count and revenue per mode
    - Range membership uses the recognition timestamp (`paid_at` for ONLINE, COD_CONFIRMED transition time for COD); CANCELLED/EXPIRED/PAYMENT_FAILED excluded; refunded-after-recognition revenue reported separately
    - _Requirements: 8.1, 8.2, 8.3, 8.4, 8.5, 8.7, 8.8_

  - [x] 15.2 Implement report endpoints with parameter validation
    - All endpoints under `/api/admin/reports/**`; start-after-end range, bad granularity, or limit outside 1–100 → `REPORT_PARAMS_INVALID` (400)
    - _Requirements: 8.6, 8.9_

  - [ ]* 15.3 Write reports integration tests
    - `ReportsIT`: seeded orders across statuses → totals exclude CANCELLED/EXPIRED/PAYMENT_FAILED/REFUNDED; COD-vs-prepaid split sums match totals; empty range yields AOV 0.00; param validation errors
    - _Requirements: 8.1, 8.4, 8.5, 8.8, 8.9_

- [x] 16. Security configuration
  - [x] 16.1 Extend `SecurityConfig` matchers
    - Add `permitAll` for `GET /api/content/**` and `POST /api/payments/webhook` (and public product reviews GET), keeping `anyRequest().authenticated()` and `/api/admin/**` → `hasRole("ADMIN")`
    - Unauthenticated → 401 with `{code, message}` body regardless of role claims; authenticated non-ADMIN on `/api/admin/**` → 403 with `{code, message}` body
    - _Requirements: 7.5, 10.4, 10.8_

  - [ ]* 16.2 Write security matcher integration tests
    - Anonymous access allowed only for catalog reads, content reads, public reviews, webhook; 401/403 contract on protected and admin routes
    - _Requirements: 7.5, 10.4, 10.8_

- [ ] 17. Checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 18. Storefront frontend
  - [x] 18.1 Create `lib/razorpay.ts` and `api/payments.ts`
    - Load Checkout.js once from the Razorpay CDN (never bundled); `openCheckout(opts)` promise wrapper; `verifyPayment(...)` client; order-create response typing extended to `{ order, payment? }` — only the public key id reaches the browser
    - _Requirements: 1.7, 1.20_

  - [x] 18.2 Extend `CheckoutPage` with the ONLINE payment flow
    - Enable payment-mode ONLINE: place order → open Razorpay modal → on success POST `/api/payments/verify` → navigate to confirmation; failure/dismiss leaves the order re-payable with an error message
    - _Requirements: 1.7, 1.8, 1.16_

  - [ ] 18.3 Add the coupon input to checkout
    - Coupon field wired to `/api/checkout/quote`: refetch on apply, render the discount line, surface `COUPON_*` error messages inline
    - _Requirements: 3.1, 3.5, 3.6, 3.7, 3.8, 3.14_

  - [ ] 18.4 Wire buy-now on the product page
    - "Set Your Intention" buy-now calls `/api/orders/buy-now` with variant, qty, address, payment mode, optional coupon; ONLINE continues into the Razorpay modal flow; COD navigates to confirmation
    - _Requirements: 2.1, 2.2, 2.3_

  - [ ] 18.5 Build the reviews storefront UI
    - "Soulstar Echoes" on the product page renders APPROVED reviews from the public endpoint; review CTA on unreviewed DELIVERED/COD_SETTLED items in order history; pending-moderation notice after submission
    - _Requirements: 4.11, 4.12, 4.13_

  - [ ] 18.6 Wire home page content blocks
    - Trust strip, testimonials, and FAQ sections populated from `/api/content`; a failed request or empty type omits that section while the rest render
    - _Requirements: 5.5, 5.8_

  - [ ] 18.7 Add the invoice download button to the order detail page
    - Download `GET /api/orders/{id}/invoice` as a PDF for confirmed orders; hide/disable for unconfirmed statuses
    - _Requirements: 6.3, 6.4_

  - [ ]* 18.8 Write storefront component tests
    - vitest + RTL (globals OFF, `// @vitest-environment jsdom`, `afterEach(cleanup)`): CheckoutPage ONLINE flow with mocked `lib/razorpay.ts` and API clients; coupon apply/refetch and inline `COUPON_*` errors; review form visibility and pending notice; home sections omitted on empty content
    - _Requirements: 1.7, 3.1, 4.12, 4.13, 5.8_

- [ ] 19. Admin panel
  - [x] 19.1 Implement `AdminRoute` guard, `AdminLayout`, and `/admin/**` routing
    - Unauthenticated users redirected to login; authenticated non-ADMIN users redirected to the storefront home without rendering admin content or issuing any `/api/admin/**` request; ADMIN users get the layout with navigation to all admin pages
    - _Requirements: 7.1, 7.2_

  - [x] 19.2 Create `api/admin/*.ts` API clients
    - Typed clients for products, inventory, orders, coupons, reviews, content blocks, and reports admin endpoints; shared `{code, message}` error extraction
    - _Requirements: 7.4, 7.7_

  - [ ] 19.3 Build `ProductsAdmin`, `ProductEditor`, and `InventoryAdmin` pages
    - CRUD through `/api/admin/**` only, reflecting endpoint responses in displayed data before further actions; errors show the `{code, message}` message and preserve unsaved form input
    - _Requirements: 7.2, 7.4, 7.7_

  - [~] 19.4 Build `OrdersAdmin` and `OrderDetailAdmin` pages
    - List with status/payment-method filters and pagination; detail offers only the legal transitions for the current status (none for terminal statuses); FULFILLED → SHIPPED requires non-empty tracking reference and courier before submitting; refund action with confirmation
    - Surface the needs-manual-review indicator (oversell at confirmation, coupon exhaustion at PAID) on the order detail so flagged orders are visible to admins
    - _Requirements: 1.3, 3.15, 7.2, 7.3, 7.4, 7.6, 7.7_

  - [ ] 19.5 Build the `CouponsAdmin` page
    - Create, list, update, deactivate coupons with client-side mirrors of the write validation; server validation errors displayed with form input preserved
    - _Requirements: 7.2, 7.4, 7.7_

  - [ ] 19.6 Build the `ReviewsModeration` page
    - Moderation queue with status filter and pagination; approve/reject actions reflecting the response before further actions
    - _Requirements: 7.2, 7.4_

  - [ ] 19.7 Build the `ContentBlocksEditor` page
    - Type-specific payload forms (trust strip items, testimonial, FAQ, rich text), upsert by block key, sort order and active toggles, delete; validation errors preserve input
    - _Requirements: 7.2, 7.4, 7.7_

  - [ ] 19.8 Build the `ReportsDashboard` page
    - Sales totals, revenue-over-time chart with granularity picker, best sellers with metric/limit controls, COD-vs-prepaid split from `/api/admin/reports/**`
    - _Requirements: 7.2, 8.1, 8.2, 8.3, 8.4_

  - [-]* 19.9 Write admin panel component tests
    - `AdminRoute` guard (non-admin redirected, admin renders); `OrdersAdmin` offers only legal transitions and requires tracking on ship; `CouponsAdmin` CRUD; `ReviewsModeration` approve/reject; `ContentBlocksEditor` payload forms; error bodies displayed with input preserved
    - _Requirements: 7.1, 7.3, 7.6, 7.7_

- [ ] 20. Deployment and configuration hardening
  - [ ] 20.1 Create per-environment Spring configuration
    - Profile-specific config sourcing Razorpay key id, key secret, and webhook secret from environment variables with distinct values per environment; startup aborts before serving requests when any is missing (wired through task 6.1 validation), naming the missing value
    - _Requirements: 10.2, 10.6_

  - [x] 20.2 Write the Nginx reverse proxy configuration
    - TLS termination in front of the Spring Boot API, HTTP → HTTPS redirect for all plain requests, proxy pass for `/api/` and SPA static serving with history fallback
    - _Requirements: 10.1_

  - [ ] 20.3 Write an idempotent Razorpay webhook registration script
    - Script (run per environment) that registers the deployment's webhook URL with Razorpay for `payment.captured`, `order.paid`, `payment.failed`, and `refund.processed`, updating the existing registration when present
    - _Requirements: 10.5_

- [ ] 21. Final checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional (unit, property, and integration tests) and can be skipped for a faster MVP
- Each task references specific acceptance criteria from requirements.md for traceability
- Property tests P1–P11 come from the design's Correctness Properties section and use jqwik; concurrency-sensitive properties (P2, P3, P4, P9, P10, P11) run as jqwik-driven Testcontainers `*IT` tests, with property numbers in test names (e.g. `p2_stockDecrementedExactlyOnce`)
- Migrations are forward-only Flyway V4–V8; money is `NUMERIC(10,2)` rounded HALF_UP; all errors use the `{code, message}` contract
- Manual E2E against Razorpay test mode (master design §Testing) happens outside this task list as it is not a coding activity

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.6", "2.2", "3.2", "4.3", "6.4", "7.8", "7.10", "7.12", "11.1", "12.4", "13.3", "14.3", "15.3", "16.2", "20.1"] },
    { "id": 1, "tasks": ["3.3", "4.4", "7.3", "7.4", "9.3", "11.2", "12.5", "14.4", "18.3", "19.3", "20.3"] },
    { "id": 2, "tasks": ["7.5", "7.11", "9.4", "9.5", "11.3", "18.4", "19.5", "19.6"] },
    { "id": 3, "tasks": ["18.5", "18.6", "19.4", "19.7"] },
    { "id": 4, "tasks": ["18.7", "18.8", "19.8", "19.9"] }
  ]
}
```
