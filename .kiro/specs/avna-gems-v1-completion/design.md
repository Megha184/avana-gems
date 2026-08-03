# Design Document: Avna Gems v1 Completion

## Overview

This spec designs the remaining work that takes Avna Gems from its current
partially-built state (Phases 1–4: auth, catalog, COD cart/orders, restyled
storefront) to the **full v1** described in the master design spec
(`docs/specs/2026-07-15-avna-gems-ecommerce-design.md`). Everything from Phases
1–4 is treated as a stable foundation and is **not** re-planned here.

The completion work spans ten areas, delivered as new backend modules
(`payment`, `coupon`, `review`, `content`, `invoice`, `report`, `admin`
surfaces) plus the React admin panel and the wiring of storefront placeholders
to real data:

1. **Razorpay ONLINE payments** — server-authoritative order creation, HMAC
   signature verification, webhook-as-primary-confirmation with a scheduled
   polling reconciliation fallback (Razorpay status-fetch APIs) for delayed or
   missing webhooks, exactly-once stock decrement, scheduled expiry of stale
   orders, and refunds.
2. **Buy-now direct checkout** — single-item ONLINE/COD checkout bypassing the cart.
3. **Coupons** — code-based PERCENT/FLAT discounts applied at quote/checkout,
   with defined stacking rules against the prepaid discount, and admin CRUD.
4. **Reviews** — verified-purchase, moderated reviews with denormalized rating
   recompute, and the "Soulstar Echoes" storefront surface.
5. **Content blocks** — admin-editable JSONB content driving the home trust
   strip, testimonials, and FAQs.
6. **GST invoicing** — PDF invoice per confirmed order.
7. **Admin panel (Phase 5)** — role-gated React UI over all admin APIs.
8. **Reports/analytics** — backend endpoints for the admin dashboards.
9. **Order status machine completion** — full state graph + admin-driven transitions.
10. **Deployment/config hardening** — Nginx, TLS, per-env config, live keys, webhook registration.

All work continues the established conventions: base package
`com.avnagems.api`, endpoints under `/api/` (admin under `/api/admin/**`),
Flyway forward-only migrations (next is **V4**), money as
`BigDecimal`/`NUMERIC(10,2)` rounded `HALF_UP`, GST-inclusive prices, the
`{code,message}` error contract via `ApiException` + `GlobalExceptionHandler`,
Testcontainers integration tests (`*IT`), React 19 + Vite + TS with
vitest/RTL (globals OFF), server-authoritative pricing, idempotent webhook
processing, and config-driven pricing via `PricingProperties`.

### Scope guardrails (what this design does NOT change)

- Auth, JWT filter, `SecurityConfig` matcher structure (extended, not rewritten).
- Catalog entities/APIs, denormalized read fields, `PricingUtil.discountPercent`.
- Existing COD path in `OrderService.placeCod` (refactored/extended, behaviour preserved).
- The Phase-4 design system, tokens, and voice mapping.
- Out of scope for v1 (per master spec §1): multi-currency, wishlists,
  subscriptions, multi-warehouse inventory, shipping-aggregator API, mobile apps.

---

## Architecture

### System context

```mermaid
graph TD
    SPA[React SPA storefront + /admin] -->|HTTPS /api| NGINX[Nginx TLS reverse proxy]
    SPA -->|Checkout.js browser SDK| RZP[Razorpay Checkout]
    NGINX --> API[Spring Boot API com.avnagems.api]
    API --> DB[(PostgreSQL 16)]
    API -->|Orders / Refunds / status-fetch polling REST| RZPAPI[Razorpay REST API]
    RZPAPI -->|payment.captured / order.paid / refund.processed webhooks| API
    API -->|invoice PDF stream| SPA
    RZPAPI -->|T+2 settlement| BANK[Business bank account]
```

### Backend module map (new + extended)

```mermaid
graph LR
    subgraph existing[Existing - foundation]
        auth
        catalog
        cart
        account
        common[common: PricingUtil, PricingProperties, ApiException]
    end
    subgraph new[This spec]
        order[order - extended: online, buy-now, status machine, admin txns]
        payment[payment - Razorpay, webhook, reconciliation poll, refund, expiry job]
        coupon[coupon - CRUD + application]
        review[review - verified purchase + moderation]
        content[content - content_blocks]
        invoice[invoice - PDF generation]
        report[report - analytics queries]
    end
    order --> payment
    order --> coupon
    order --> cart
    order --> catalog
    payment --> order
    review --> order
    review --> catalog
    invoice --> order
    report --> order
    content --> nothing[public read + admin write]
```

### Request routing / security layers

- **Public GET:** `/api/products/**`, `/api/collections/**`, `/api/content/**`
  (published content blocks), `/api/products/{slug}/reviews` (approved reviews only).
- **Public POST (unauthenticated but signature/secret-verified):**
  `/api/payments/webhook`.
- **Authenticated customer:** `/api/cart/**`, `/api/addresses/**`,
  `/api/orders/**`, `/api/orders/buy-now`, `/api/payments/verify`,
  `/api/checkout/quote`, review write, invoice download for own order.
- **Admin (`ROLE_ADMIN`):** everything under `/api/admin/**` — catalog (existing),
  orders management, coupons CRUD, review moderation, content blocks editor,
  reports.

`SecurityConfig` is extended with two new `permitAll` matchers
(`GET /api/content/**` and `POST /api/payments/webhook`) while keeping
`anyRequest().authenticated()` and the `/api/admin/**` → `hasRole("ADMIN")` rule.

### Migration plan (Flyway, forward-only from V4)

| Version | Purpose |
|---|---|
| `V4__create_payments.sql` | `payments` table; add `razorpay_order_id`, `key_id` linkage; add order columns `paid_at`, `stock_decremented` guard |
| `V5__order_status_and_coupons.sql` | add `coupon_id`, `coupon_code`, `coupon_discount` to `orders`; `coupons` table; extend order status set (no DB enum — status is `VARCHAR`, so no type change, only new allowed values) |
| `V6__create_reviews.sql` | `reviews` table + unique `(user_id, product_id, order_id)` |
| `V7__create_content_blocks.sql` | `content_blocks` table (JSONB payload) |
| `V8__order_admin_fields.sql` | `tracking_ref`, `courier`, `cod_settled_at`, `cancelled_at`, `refunded_at`, `rto_at` audit columns on `orders` |

Each migration ships with a schema `*IT` mirroring the existing
`OrderSchemaIT`/`CatalogSchemaIT` pattern.

---

## Sequence Diagrams

### Online (Razorpay) checkout — happy path

```mermaid
sequenceDiagram
    participant C as Customer (SPA)
    participant API as Spring Boot API
    participant RZP as Razorpay
    participant DB as PostgreSQL

    C->>API: POST /api/orders {addressId, paymentMode:ONLINE, couponCode?}
    API->>API: recompute prices server-side (cart + coupon + prepaid)
    API->>DB: INSERT order status=PENDING_PAYMENT (stock NOT decremented)
    API->>RZP: Orders API create(amount=paise, receipt=orderId)
    RZP-->>API: razorpay_order_id
    API->>DB: INSERT payment (razorpay_order_id, status=CREATED)
    API-->>C: {orderId, razorpayOrderId, keyId, amount}
    C->>RZP: open Checkout.js modal, pay (UPI/card/netbanking)
    RZP-->>C: razorpay_payment_id + razorpay_signature
    C->>API: POST /api/payments/verify {razorpayOrderId, paymentId, signature}
    API->>API: HMAC-SHA256 verify(order_id|payment_id, keySecret)
    API->>DB: mark payment SIGNATURE_VERIFIED (provisional)
    API-->>C: {status: verified} (redirect to confirmation)
    RZP->>API: POST /api/payments/webhook payment.captured (signed)
    API->>API: verify webhook signature; check idempotency by event id
    API->>DB: confirm order -> PAID, decrement stock exactly-once, save
    API-->>RZP: 200 OK (only after durable commit)
```

### Webhook idempotency + out-of-order arrival

```mermaid
sequenceDiagram
    participant RZP as Razorpay
    participant API as API
    participant DB as DB

    Note over RZP,API: verify and webhook may arrive in any order, possibly twice
    RZP->>API: webhook payment.captured (event_id=E1)
    API->>DB: SELECT processed_events WHERE id=E1
    alt already processed
        API-->>RZP: 200 (no-op)
    else first time
        API->>DB: INSERT processed_events(E1) [unique guard]
        API->>DB: UPDATE orders SET status=PAID WHERE id=? AND status=PENDING_PAYMENT
        API->>DB: decrement stock per line (row-level guard)
        API-->>RZP: 200
    end
```

### Polling reconciliation — webhook fallback

Webhooks are the primary, lowest-latency confirmation path, but confirmation
MUST NOT depend solely on webhook delivery (webhook not yet configured,
Razorpay delivery failure, or prolonged delay). A scheduled reconciliation
job polls the Razorpay status-fetch APIs for stuck orders and confirms them
through **the same idempotent confirmation logic** the webhook uses.

```mermaid
sequenceDiagram
    participant J as PaymentReconciliationJob (@Scheduled)
    participant DB as DB
    participant RZP as Razorpay REST API

    J->>DB: SELECT orders status=PENDING_PAYMENT with payment in (CREATED, SIGNATURE_VERIFIED)<br/>AND created_at < now() - reconcile-min-age
    loop each candidate order
        J->>RZP: GET /orders/{razorpay_order_id}/payments (fetch payments for order)
        RZP-->>J: payments[] with statuses
        alt a payment is captured
            J->>DB: confirmPaid(orderId, paymentEntity) — same guarded<br/>PENDING_PAYMENT→PAID + stock_decremented gate as webhook
        else all payments failed
            J->>DB: UPDATE ... SET status=PAYMENT_FAILED WHERE status=PENDING_PAYMENT
        else still authorized/pending
            Note over J,DB: no-op; retry next cycle (expiry job bounds the window)
        end
    end
    Note over J,RZP: also polls Refunds API status for payments in REFUND_PENDING<br/>whose refund.processed webhook never arrived
```

### Refund flow

```mermaid
sequenceDiagram
    participant A as Admin (SPA)
    participant API as API
    participant RZP as Razorpay
    participant DB as DB

    A->>API: POST /api/admin/orders/{id}/refund {amount?, reason?}
    API->>API: assert order in PAID/DELIVERED, has captured payment
    API->>RZP: Refunds API create(payment_id, amount)
    RZP-->>API: refund_id status=processing
    API->>DB: record refund intent on payment (REFUND_PENDING)
    API-->>A: 202 accepted
    RZP->>API: POST /api/payments/webhook refund.processed (signed)
    API->>DB: order -> REFUNDED (idempotent)
    API-->>RZP: 200
    Note over API,RZP: fallback: reconciliation job polls GET /refunds/{refund_id}<br/>and applies the same idempotent REFUNDED transition if the webhook never arrives
```

### Scheduled expiry of stale PENDING_PAYMENT orders

```mermaid
sequenceDiagram
    participant J as @Scheduled job (every 5 min)
    participant DB as DB
    J->>DB: SELECT orders status=PENDING_PAYMENT AND created_at < now()-30min
    loop each stale order
        J->>DB: UPDATE ... SET status=EXPIRED WHERE id=? AND status=PENDING_PAYMENT
        Note over J,DB: no stock to release (never decremented for unpaid online)
    end
```

---

## Data Models

New and modified tables. Money is `NUMERIC(10,2)`; timestamps `TIMESTAMPTZ`;
identity columns follow the existing `BIGSERIAL PRIMARY KEY` style used in
`V1`–`V3`.

### `payments` (new — V4)

```sql
CREATE TABLE payments (
    id                  BIGSERIAL PRIMARY KEY,
    order_id            BIGINT NOT NULL REFERENCES orders(id),
    razorpay_order_id   VARCHAR(64)  NOT NULL UNIQUE,
    razorpay_payment_id VARCHAR(64)  UNIQUE,
    amount              NUMERIC(10,2) NOT NULL,      -- rupees; paise derived on send
    currency            VARCHAR(3)   NOT NULL DEFAULT 'INR',
    status              VARCHAR(32)  NOT NULL,        -- CREATED|SIGNATURE_VERIFIED|CAPTURED|FAILED|REFUND_PENDING|REFUNDED
    method              VARCHAR(32),                  -- upi|card|netbanking (from Razorpay)
    razorpay_refund_id  VARCHAR(64)  UNIQUE,
    refund_amount       NUMERIC(10,2),
    raw_payload         JSONB,                         -- last webhook/verify payload
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_order ON payments(order_id);
```

**Validation / invariants**
- Exactly one `payments` row per ONLINE order (created at order placement).
- `razorpay_order_id` unique; `razorpay_payment_id` unique when present.
- `amount` equals the order `total` at creation time (paise = `amount × 100`).

### `processed_webhook_events` (new — V4, idempotency ledger)

```sql
CREATE TABLE processed_webhook_events (
    event_id     VARCHAR(80) PRIMARY KEY,   -- Razorpay x-razorpay-event-id (or payload id)
    event_type   VARCHAR(64) NOT NULL,
    processed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

**Invariant:** processing any webhook is gated by a single-row insert into this
table; a duplicate event id violates the PK and short-circuits to a no-op 200.

### `orders` (modified — V4/V5/V8)

New columns added to the existing table:

```sql
ALTER TABLE orders ADD COLUMN paid_at            TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN stock_decremented  BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE orders ADD COLUMN coupon_id          BIGINT REFERENCES coupons(id);
ALTER TABLE orders ADD COLUMN coupon_code        VARCHAR(40);
ALTER TABLE orders ADD COLUMN coupon_discount    NUMERIC(10,2) NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN tracking_ref       VARCHAR(120);
ALTER TABLE orders ADD COLUMN courier            VARCHAR(120);
ALTER TABLE orders ADD COLUMN cod_settled_at     TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN cancelled_at       TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN refunded_at        TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN rto_at             TIMESTAMPTZ;
```

- `stock_decremented` is the exactly-once guard: stock is decremented for an
  ONLINE order **only** on the PENDING_PAYMENT→PAID transition, gated by
  flipping this flag from `false`→`true` in the same guarded update.
- `coupon_discount` is a separate money field; the order total formula becomes
  `total = subtotal − coupon_discount − prepaid_discount + cod_fee` (mode-dependent).

### `coupons` (new — V5)

```sql
CREATE TABLE coupons (
    id           BIGSERIAL PRIMARY KEY,
    code         VARCHAR(40)  NOT NULL UNIQUE,   -- stored/compared uppercase
    type         VARCHAR(10)  NOT NULL,          -- PERCENT | FLAT
    value        NUMERIC(10,2) NOT NULL,         -- percent (0-100) or flat rupees
    min_order    NUMERIC(10,2) NOT NULL DEFAULT 0,
    valid_from   TIMESTAMPTZ,
    valid_to     TIMESTAMPTZ,
    usage_limit  INT,                            -- null = unlimited
    used_count   INT NOT NULL DEFAULT 0,
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT coupons_type_check  CHECK (type IN ('PERCENT','FLAT')),
    CONSTRAINT coupons_value_check CHECK (value >= 0),
    CONSTRAINT coupons_pct_range   CHECK (type <> 'PERCENT' OR value <= 100)
);
CREATE INDEX idx_coupons_active_code ON coupons(active, code);
```

**Validation rules**
- `code` unique, normalized uppercase, `^[A-Z0-9_-]{3,40}$`.
- PERCENT `value` in `[0,100]`; FLAT `value ≥ 0`.
- Applicable only when: `active`, now within `[valid_from, valid_to]` (nulls =
  open-ended), `subtotal ≥ min_order`, and `usage_limit` not exhausted.
- `used_count` incremented exactly once per successfully placed order that used
  the coupon (COD at placement; ONLINE at PAID confirmation) — never on quote.

### `reviews` (new — V6)

```sql
CREATE TABLE reviews (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES users(id),
    product_id BIGINT NOT NULL REFERENCES products(id),
    order_id   BIGINT NOT NULL REFERENCES orders(id),
    rating     SMALLINT NOT NULL,
    title      VARCHAR(160),
    body       TEXT,
    status     VARCHAR(10) NOT NULL DEFAULT 'PENDING',  -- PENDING|APPROVED|REJECTED
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    moderated_at TIMESTAMPTZ,
    CONSTRAINT reviews_rating_check CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT reviews_status_check CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    CONSTRAINT uq_review_user_product_order UNIQUE (user_id, product_id, order_id)
);
CREATE INDEX idx_reviews_product_status ON reviews(product_id, status);
```

**Validation / invariants**
- A review may be created **only** if the user has a `DELIVERED` (or
  `COD_SETTLED`) order (`order_id`) containing a variant of `product_id`
  (verified purchase). Enforced in service, not DB.
- One review per (user, product, order) — the unique constraint.
- `products.avg_rating` and `products.review_count` (existing denormalized
  columns) are recomputed from **APPROVED** reviews on every approve/reject.

### `content_blocks` (new — V7)

```sql
CREATE TABLE content_blocks (
    id          BIGSERIAL PRIMARY KEY,
    block_key   VARCHAR(80) NOT NULL UNIQUE,   -- e.g. 'home.trust_strip'
    type        VARCHAR(16) NOT NULL,          -- TRUST_STRIP|TESTIMONIAL|FAQ|RICH_TEXT
    payload     JSONB NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT content_type_check
        CHECK (type IN ('TRUST_STRIP','TESTIMONIAL','FAQ','RICH_TEXT'))
);
CREATE INDEX idx_content_active_type_sort ON content_blocks(active, type, sort_order);
```

**Payload shape (validated at the DTO layer, stored as JSONB):**
- `TRUST_STRIP`: `{ "items": [{ "icon": "verified", "label": "100% Natural" }] }`
- `TESTIMONIAL`: `{ "author": "...", "quote": "...", "rating": 5 }`
- `FAQ`: `{ "question": "...", "answer": "..." }`
- `RICH_TEXT`: `{ "html": "...sanitized..." }`

Public read returns only `active` blocks, grouped by `type`, ordered by
`sort_order`.

### Entity relationship overview

```mermaid
erDiagram
    orders ||--o{ order_items : contains
    orders ||--|| payments : "ONLINE has one"
    orders }o--o| coupons : "optional"
    orders ||--o{ reviews : "enables (delivered)"
    products ||--o{ reviews : receives
    users ||--o{ reviews : writes
    products ||--o{ product_variants : has
    order_items }o--|| product_variants : references
```

---

## Order Status Machine (completed)

The existing `OrderStatus` enum already contains every state needed
(`COD_CONFIRMED, PENDING_PAYMENT, PAID, CANCELLED, FULFILLED, SHIPPED,
DELIVERED, COD_SETTLED, REFUNDED`). This spec adds two states —
`PAYMENT_FAILED` and `EXPIRED`, and optionally `RTO_RETURNED` — and formalizes
allowed transitions in a single `OrderStateMachine` guard used by both the
payment flow and admin-driven transitions. Because status is a `VARCHAR(32)`
column (no DB enum), adding enum values needs no migration.

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: place ONLINE
    [*] --> COD_CONFIRMED: place COD

    PENDING_PAYMENT --> PAID: webhook payment.captured / reconciliation poll
    PENDING_PAYMENT --> PAYMENT_FAILED: webhook payment.failed / reconciliation poll
    PENDING_PAYMENT --> EXPIRED: scheduled expiry (>30m)
    PENDING_PAYMENT --> CANCELLED: admin/customer cancel

    PAID --> FULFILLED: admin
    COD_CONFIRMED --> FULFILLED: admin
    FULFILLED --> SHIPPED: admin (tracking_ref)
    SHIPPED --> DELIVERED: admin
    SHIPPED --> RTO_RETURNED: admin (COD return)

    DELIVERED --> COD_SETTLED: admin (COD remittance)
    PAID --> REFUNDED: admin refund
    DELIVERED --> REFUNDED: admin refund

    COD_CONFIRMED --> CANCELLED: admin (pre-ship)
    PAID --> CANCELLED: admin (pre-ship, triggers refund)
    FULFILLED --> CANCELLED: admin (pre-ship, triggers refund if ONLINE)
```

**Transition rules table** (source of truth for `OrderStateMachine.canTransition`):

| From | Allowed To | Actor / trigger | Side effects |
|---|---|---|---|
| PENDING_PAYMENT | PAID | webhook or reconciliation poll | decrement stock (once), `paid_at`, coupon `used_count++`, email |
| PENDING_PAYMENT | PAYMENT_FAILED | webhook or reconciliation poll | none |
| PENDING_PAYMENT | EXPIRED | scheduler | none (no stock reserved) |
| PENDING_PAYMENT | CANCELLED | admin | none |
| COD_CONFIRMED | FULFILLED / CANCELLED | admin | CANCELLED restores stock |
| PAID | FULFILLED / CANCELLED / REFUNDED | admin | CANCELLED/REFUNDED → Razorpay refund + restore stock |
| FULFILLED | SHIPPED / CANCELLED | admin | SHIPPED requires `tracking_ref` |
| SHIPPED | DELIVERED / RTO_RETURNED | admin | RTO restores stock (COD) |
| DELIVERED | COD_SETTLED / REFUNDED | admin | COD_SETTLED sets `cod_settled_at` |

Any transition not in the table throws
`ApiException(422, "INVALID_STATUS_TRANSITION", ...)`.

---

## Components and Interfaces

Notation: Java for backend (matching the existing codebase style), TypeScript
for frontend. Signatures show intent; formal pre/post-conditions follow in the
Low-Level Design section.

### payment module (`com.avnagems.api.payment`)

```java
// Razorpay REST wrapper — the ONLY class that talks to Razorpay. Secret + webhook
// secret injected from config, never exposed to clients. Covers all three API
// surfaces: order/refund creation, status-fetch (polling), and — indirectly —
// the webhook events these APIs mirror.
interface RazorpayClient {
    RazorpayOrder createOrder(long amountPaise, String receipt, String currency);
    RazorpayRefund createRefund(String razorpayPaymentId, Long amountPaise); // amount null = full
    // status-fetch surface — used by the reconciliation polling job
    List<RazorpayPayment> fetchPaymentsForOrder(String razorpayOrderId);  // GET /orders/{id}/payments
    RazorpayRefund fetchRefund(String razorpayRefundId);                  // GET /refunds/{id}
}

@Service
class SignatureVerifier {
    // HMAC-SHA256(razorpayOrderId + "|" + razorpayPaymentId, keySecret) == signature
    boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature);
    // HMAC-SHA256(rawBody, webhookSecret) == header signature
    boolean verifyWebhookSignature(String rawBody, String headerSignature);
}

@Service
class PaymentService {
    // Called by OrderService when an ONLINE order is created.
    PaymentInitResponse initForOrder(Order order);            // creates razorpay order + payments row
    VerifyResult verify(Long userId, VerifyRequest req);       // signature check, provisional mark
    void handleWebhook(String rawBody, String signatureHeader);// idempotent, primary confirmation path
    void refund(Order order, BigDecimal amount, String reason);// admin-initiated
    // SHARED confirmation core — invoked by BOTH the webhook handler and the
    // reconciliation poll; contains the guarded PENDING_PAYMENT→PAID transition
    // and the stock_decremented exactly-once gate (LLD-3).
    void confirmPaid(Long orderId, CapturedPayment payment);
    void markFailed(Long orderId);                             // guarded → PAYMENT_FAILED
    void markRefunded(Long orderId, RefundInfo refund);        // guarded → REFUNDED, idempotent
}

@Component
class PendingPaymentExpiryJob {
    @Scheduled(fixedDelayString = "${avna.payment.expiry-scan-ms:300000}")
    void expireStalePendingOrders();   // >avna.payment.pending-ttl-min (default 30)
}

@Component
class PaymentReconciliationJob {
    // Polling fallback when webhooks are delayed, unregistered, or lost.
    // Polls Razorpay status-fetch APIs and converges on PaymentService.confirmPaid /
    // markFailed / markRefunded — never a separate confirmation path.
    @Scheduled(fixedDelayString = "${avna.payment.reconcile-scan-ms:120000}")
    void reconcilePendingPayments();   // PENDING_PAYMENT orders, payment CREATED|SIGNATURE_VERIFIED,
                                       // older than avna.payment.reconcile-min-age-sec (default 90)
    @Scheduled(fixedDelayString = "${avna.payment.reconcile-refund-scan-ms:300000}")
    void reconcilePendingRefunds();    // payments in REFUND_PENDING with a razorpay_refund_id
}

@RestController
class PaymentController {
    @PostMapping("/api/payments/verify")  VerifyResult verify(Principal p, @Valid @RequestBody VerifyRequest r);
    @PostMapping("/api/payments/webhook") ResponseEntity<Void> webhook(@RequestBody String rawBody,
                                                                       @RequestHeader("X-Razorpay-Signature") String sig,
                                                                       @RequestHeader(value="X-Razorpay-Event-Id", required=false) String eventId);
}
```

**DTOs**
- `PaymentInitResponse(Long orderId, String razorpayOrderId, String keyId, long amountPaise, String currency)`
- `VerifyRequest(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature)`
- `VerifyResult(String status)` — `"verified"` or throws.

**Config (`avna.payment.*` bound to `RazorpayProperties`)**
- `key-id`, `key-secret`, `webhook-secret` (all from env; secret + webhook-secret backend-only)
- `pending-ttl-min` (default 30), `expiry-scan-ms` (default 300000)
- `reconcile-scan-ms` (default 120000), `reconcile-min-age-sec` (default 90 —
  gives the webhook a head start so polling rarely races it),
  `reconcile-refund-scan-ms` (default 300000)

### order module (extended)

```java
@Service
class OrderService {
    // existing: quote(...), placeCod(...) refactored into a shared placeOrder(...)
    OrderCreateResult placeOrder(Long userId, PlaceOrderRequest req);      // COD or ONLINE (cart)
    OrderCreateResult placeBuyNow(Long userId, BuyNowRequest req);         // COD or ONLINE (single variant)
    // status transitions (admin) delegate to OrderStateMachine + side effects
    OrderDto transition(Long orderId, OrderStatus target, TransitionArgs args);
}

@Service
final class OrderStateMachine {
    boolean canTransition(OrderStatus from, OrderStatus target);
    void assertTransition(OrderStatus from, OrderStatus target); // throws INVALID_STATUS_TRANSITION
}
```

- `OrderCreateResult` is a sealed-ish record union: for COD it carries the
  confirmed `OrderDto`; for ONLINE it carries `OrderDto` (PENDING_PAYMENT) +
  `PaymentInitResponse`.
- `BuyNowRequest(Long variantId, int qty, Long addressId, PaymentMode paymentMode, String couponCode)`.
- `PlaceOrderRequest` gains an optional `couponCode` field (backward compatible).

### coupon module (`com.avnagems.api.coupon`)

```java
@Service
class CouponService {
    CouponApplication evaluate(String code, BigDecimal subtotal); // pure-ish read: validity + computed discount
    void redeem(Coupon coupon);                                   // used_count++ atomic, at order confirmation
    // admin CRUD
    CouponDto create(CouponWriteRequest r); List<CouponDto> list(); CouponDto update(Long id, CouponWriteRequest r); void deactivate(Long id);
}
```

- `CouponApplication(Coupon coupon, BigDecimal discount, boolean applicable, String reason)`.
- Coupon discount feeds `OrderPricingService` (see below); it applies to
  `subtotal` **before** the prepaid discount.

### review module (`com.avnagems.api.review`)

```java
@Service
class ReviewService {
    ReviewDto create(Long userId, ReviewWriteRequest r);          // verified-purchase guard
    List<ReviewDto> listApprovedForProduct(Long productId);       // public
    List<ReviewDto> listReviewable(Long userId);                  // delivered items not yet reviewed
    // admin moderation
    Page<ReviewDto> moderationQueue(ReviewStatus status, Pageable p);
    ReviewDto moderate(Long reviewId, ReviewStatus decision);      // APPROVED/REJECTED -> recompute product aggregates
}

@Service
class ProductRatingRecalculator {
    void recompute(Long productId); // avg_rating, review_count from APPROVED reviews; HALF_UP 1dp
}
```

### content module (`com.avnagems.api.content`)

```java
@Service
class ContentService {
    Map<String, List<ContentBlockDto>> published();               // public: active blocks grouped by type
    // admin CRUD
    List<ContentBlockDto> listAll(); ContentBlockDto upsert(ContentBlockWriteRequest r); void delete(Long id);
}
```

### invoice module (`com.avnagems.api.invoice`)

```java
@Service
class InvoiceService {
    byte[] renderPdf(Order order);   // GST invoice: order no, GSTIN, line items, tax breakout, totals
}

@RestController
class InvoiceController {
    // customer downloads own; admin downloads any
    @GetMapping(value="/api/orders/{id}/invoice", produces=MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> download(Principal p, @PathVariable Long id);
}
```

- PDF via a lightweight library (OpenPDF) — see Dependencies. Business GSTIN and
  legal name come from config (`avna.invoice.*`). Invoice available only for
  confirmed orders (PAID/COD_CONFIRMED and beyond).

### report module (`com.avnagems.api.report`)

```java
@Service
class ReportService {
    SalesTotals salesTotals(LocalDate from, LocalDate to);            // orders count, revenue, GST, aov
    List<RevenuePoint> revenueOverTime(LocalDate from, LocalDate to, Granularity g); // day/week/month
    List<BestSeller> bestSellers(LocalDate from, LocalDate to, int limit);
    PaymentSplit codVsPrepaid(LocalDate from, LocalDate to);
}
```

- All reports count only revenue-recognized statuses (PAID and beyond for
  ONLINE; COD_CONFIRMED and beyond for COD), excluding CANCELLED/EXPIRED/
  PAYMENT_FAILED/REFUNDED (refunded revenue reported separately).
- Endpoints under `/api/admin/reports/**`.

### admin order surface

```java
@RestController
@RequestMapping("/api/admin/orders")
class AdminOrderController {
    @GetMapping                       Page<AdminOrderSummary> list(AdminOrderFilter f, Pageable p);
    @GetMapping("/{id}")              AdminOrderDetail detail(@PathVariable Long id);
    @PostMapping("/{id}/transition")  OrderDto transition(@PathVariable Long id, @Valid @RequestBody TransitionRequest r);
    @PostMapping("/{id}/refund")      ResponseEntity<Void> refund(@PathVariable Long id, @RequestBody RefundRequest r);
}
```

### Frontend (React 19 + Vite + TS)

**Storefront additions**
- `api/payments.ts` — `verifyPayment(...)`, plus order-create now returns
  `{ order, payment? }`.
- `lib/razorpay.ts` — loads `checkout.js` once, `openCheckout(opts)` promise wrapper.
- `CheckoutPage.tsx` — extended: payment-mode ONLINE now enabled; on ONLINE,
  call place-order → open Razorpay modal → on success POST verify → navigate to
  confirmation; coupon input field wired to `/api/checkout/quote`.
- `ProductPage.tsx` — "Set Your Intention" buy-now uses `/api/orders/buy-now`;
  "Soulstar Echoes" wired to real approved reviews; review write form on
  delivered items.
- `HomePage.tsx` — trust strip / testimonials / FAQ sections consume
  `/api/content`.
- `pages/OrderDetailPage.tsx` — invoice download button; review CTA for
  delivered items.

**Admin panel (`/admin/**`, role-gated via a new `AdminRoute` guard)**
- `admin/AdminLayout.tsx`, `AdminRoute.tsx` (checks `user.role === 'ADMIN'`).
- Pages: `ProductsAdmin`, `ProductEditor`, `InventoryAdmin`, `OrdersAdmin`,
  `OrderDetailAdmin` (status transitions, COD settle, refund), `CouponsAdmin`,
  `ReviewsModeration`, `ContentBlocksEditor`, `ReportsDashboard`.
- `api/admin/*.ts` clients for each admin API.

---

## Low-Level Design

Formal specifications for the critical paths promised in Components and
Interfaces. Notation: Java (matching the codebase). All money is
`BigDecimal` at `NUMERIC(10,2)` precision, rounded `HALF_UP` to 2 decimals
unless stated otherwise. Percentages are `BigDecimal` (e.g. `3`, `18`, `5`)
sourced from `PricingProperties` / coupon rows — never from the client.

### LLD-1: `OrderPricingService` — total computation

Extends the existing Phase-3 pricing engine with the coupon term. The order
of operations is normative: **coupon applies to `subtotal` BEFORE the prepaid
discount**, and the prepaid discount percent applies to the couponed base.

```java
/**
 * PriceBreakdown(subtotal, couponDiscount, prepaidDiscount, codFee, gstAmount, total)
 * All fields NUMERIC(10,2), HALF_UP.
 */
PriceBreakdown price(List<PricedLine> lines, PaymentMode mode, CouponApplication coupon) {

    // 1. Subtotal: server-side prices only (variant.sellingPrice read live)
    //    lineTotal_i = unitSellingPrice_i × qty_i        (2dp HALF_UP per line)
    BigDecimal subtotal = lines.stream()
        .map(l -> l.unitSellingPrice().multiply(BigDecimal.valueOf(l.qty()))
                    .setScale(2, RoundingMode.HALF_UP))
        .reduce(BigDecimal.ZERO, BigDecimal::add);

    // 2. Coupon discount — applied to subtotal FIRST
    //    PERCENT: couponDiscount = subtotal × value/100    (2dp HALF_UP)
    //    FLAT:    couponDiscount = min(value, subtotal)    (never drives base < 0)
    BigDecimal couponDiscount = (coupon != null && coupon.applicable())
        ? coupon.discount().min(subtotal)
        : BigDecimal.ZERO.setScale(2);
    BigDecimal couponedBase = subtotal.subtract(couponDiscount);   // ≥ 0

    // 3. Mode-dependent adjustment on the couponed base
    BigDecimal prepaidDiscount = ZERO_2DP, codFee = ZERO_2DP;
    if (mode == PaymentMode.ONLINE) {
        // prepaidDiscount = couponedBase × prepaidDiscountPercent/100  (2dp HALF_UP)
        prepaidDiscount = couponedBase
            .multiply(pricing.getPrepaidDiscountPercent())
            .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    } else { // COD
        codFee = pricing.getCod().getFee().setScale(2, RoundingMode.HALF_UP);
        // COD guard: couponedBase + codFee must not exceed cod.maxOrderTotal
    }

    // 4. Total — the normative formula
    //    total = subtotal − couponDiscount − prepaidDiscount + codFee
    BigDecimal total = subtotal.subtract(couponDiscount)
                               .subtract(prepaidDiscount)
                               .add(codFee)
                               .setScale(2, RoundingMode.HALF_UP);

    // 5. GST backout (informational component of the inclusive total)
    //    per line: gst_i = PricingUtil.inclusiveGstComponent(effectiveLineGross_i, rateFor(taxCategory_i))
    //    where effectiveLineGross_i scales lineTotal_i by the ratio total-adjustments applied
    //    (discounts reduce the taxable gross proportionally; codFee taxed at default rate)
    BigDecimal gstAmount = sumLineGstComponents(lines, subtotal, total);

    return new PriceBreakdown(subtotal, couponDiscount, prepaidDiscount, codFee, gstAmount, total);
}
```

**Preconditions**
- Every line references an existing, active variant; `qty ≥ 1`.
- `coupon` is either null or the result of `CouponService.evaluate` on this exact `subtotal`.
- `mode ∈ {ONLINE, COD}`; for COD, `couponedBase + codFee ≤ pricing.cod.maxOrderTotal` (else `ApiException(422, "COD_NOT_AVAILABLE")`).
- Client-supplied prices are never inputs — `unitSellingPrice` is read from the catalog inside the same transaction.

**Postconditions**
- `total = subtotal − couponDiscount − prepaidDiscount + codFee` exactly (2dp).
- `0 ≤ couponDiscount ≤ subtotal`; `prepaidDiscount ≥ 0`; `codFee ≥ 0`; `total ≥ 0`.
- Exactly one of `prepaidDiscount`, `codFee` may be non-zero (mode-dependent).
- `gstAmount` is a component of `total`, never added on top; `0 ≤ gstAmount < total` (for non-zero rates and totals).
- All returned fields have scale 2, rounding HALF_UP.

### LLD-2: `SignatureVerifier` — HMAC-SHA256, constant-time

```java
// Payment verify (browser callback path):
//   payload  = razorpayOrderId + "|" + razorpayPaymentId
//   expected = hexLowercase(HMAC_SHA256(payload, keySecret))
//   valid    = MessageDigest.isEqual(expected.getBytes(UTF_8), signature.getBytes(UTF_8))
boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature) {
    byte[] expected = hmacSha256Hex(razorpayOrderId + "|" + razorpayPaymentId, props.keySecret());
    return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
}

// Webhook path (source of truth):
//   payload  = raw request body bytes, EXACTLY as received (no re-serialization,
//              no charset transformation — controller takes the body as String
//              before any JSON parsing)
//   expected = hexLowercase(HMAC_SHA256(rawBody, webhookSecret))
boolean verifyWebhookSignature(String rawBody, String headerSignature) {
    byte[] expected = hmacSha256Hex(rawBody, props.webhookSecret());
    return MessageDigest.isEqual(expected, headerSignature.getBytes(StandardCharsets.UTF_8));
}
```

**Preconditions:** secrets non-blank at startup (fail-fast `@Validated` on `RazorpayProperties`); inputs non-null (null → `false`, never an exception on the webhook path).

**Postconditions:** returns `true` iff the HMAC matches byte-for-byte; comparison is constant-time (`MessageDigest.isEqual`) — never `String.equals`. No state is read or written; the method is pure.

### LLD-3: Idempotent webhook handling

```java
@Transactional
void handleWebhook(String rawBody, String signatureHeader) {
    // 1. SIGNATURE GATE — before any parsing or state change
    if (!verifier.verifyWebhookSignature(rawBody, signatureHeader)) {
        log.warn("webhook signature mismatch");           // logged + alerted
        throw new ApiException(400, "WEBHOOK_SIGNATURE_INVALID", "...");  // never processed
    }
    WebhookEvent evt = parse(rawBody);                    // event id, type, payment entity

    // 2. IDEMPOTENCY GATE — single-row insert, PK is the guard
    try {
        jdbc.update("INSERT INTO processed_webhook_events(event_id, event_type) VALUES (?, ?)",
                    evt.id(), evt.type());
    } catch (DuplicateKeyException dup) {
        return;                                           // already processed → no-op 200
    }

    switch (evt.type()) {
        case "payment.captured", "order.paid" -> confirmPaid(evt.orderId(), evt.capturedPayment());
        case "payment.failed"                 -> markFailed(evt.orderId());     // guarded UPDATE, same pattern
        case "refund.processed"               -> markRefunded(evt.orderId(), evt.refundInfo()); // idempotent via guarded UPDATE
        default -> { /* acknowledged, ignored */ }
    }
    // 3. 200 is returned ONLY if this transaction commits durably.
    //    Any exception → rollback (including the events insert) → 5xx → Razorpay retries.
}

// SHARED confirmation core — this exact method is called by BOTH the webhook
// handler (above) and the reconciliation polling job (LLD-8). There is exactly
// one PENDING_PAYMENT→PAID code path in the system.
void confirmPaid(Long orderId, CapturedPayment payment) {
    // a. Guarded status transition — first-writer-wins between
    //    verify/webhook/webhook-retry/reconciliation-poll, in any interleaving
    int updated = jdbc.update("""
        UPDATE orders SET status = 'PAID', paid_at = now()
        WHERE id = ? AND status = 'PENDING_PAYMENT'""", orderId);
    if (updated == 0) return;                             // already PAID (or EXPIRED → reconcile path)

    // b. EXACTLY-ONCE stock decrement, gated by the flag flip
    int flag = jdbc.update("""
        UPDATE orders SET stock_decremented = TRUE
        WHERE id = ? AND stock_decremented = FALSE""", orderId);
    if (flag == 1) {
        for (OrderItem line : items(orderId)) {
            int rows = jdbc.update("""
                UPDATE product_variants SET stock_qty = stock_qty - ?
                WHERE id = ? AND stock_qty >= ?""",
                line.qty(), line.variantId(), line.qty());
            if (rows == 0) { /* oversell: alert + flag order for manual review; do NOT fail the webhook */ }
        }
        couponService.redeemIfPresent(orderId);           // used_count++ exactly once (see LLD-4)
        // confirmation email/SMS enqueued here, exactly once
    }
    payments.markCaptured(payment);                       // status, method, raw_payload
}
```

**Preconditions:** raw body is the unmodified request payload; the whole handler runs in one transaction.

**Postconditions**
- A given `event_id` produces observable side effects at most once (P2).
- `orders.status` moves `PENDING_PAYMENT → PAID` at most once, regardless of how many times or in what order verify/webhook/dup-webhook/reconciliation-poll arrive — all confirmation paths funnel into this one guarded `confirmPaid`.
- Stock for the order's lines is decremented exactly once (flag flip is atomic with the transaction), whether the webhook, the poll, or both attempt confirmation.
- `stock_qty` never goes negative — the `WHERE stock_qty >= ?` predicate is the row-level concurrency guard (P3).
- HTTP 200 ⇒ durable commit; failure before commit ⇒ 5xx and full rollback, so a Razorpay retry re-runs cleanly.

**Loop invariant (per-line decrement):** before and after each iteration, every already-processed line has either been decremented exactly once with `stock_qty ≥ 0`, or been flagged for manual review; no line is decremented twice within or across webhook deliveries (the `stock_decremented` flag guards the whole loop).

### LLD-4: Coupon `evaluate` / `redeem`

```java
// evaluate — pure read, NEVER mutates used_count (quotes are free)
CouponApplication evaluate(String code, BigDecimal subtotal) {
    Coupon c = repo.findByCodeAndActiveTrue(normalize(code))        // uppercase
        .orElseThrow(() -> new ApiException(400, "COUPON_INVALID", "..."));
    Instant now = Instant.now();
    if (c.validFrom() != null && now.isBefore(c.validFrom())
     || c.validTo()   != null && now.isAfter(c.validTo()))
        throw new ApiException(422, "COUPON_EXPIRED", "...");
    if (subtotal.compareTo(c.minOrder()) < 0)
        throw new ApiException(422, "COUPON_MIN_ORDER", "...");
    if (c.usageLimit() != null && c.usedCount() >= c.usageLimit())
        throw new ApiException(422, "COUPON_EXHAUSTED", "...");

    BigDecimal discount = switch (c.type()) {
        case PERCENT -> subtotal.multiply(c.value()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        case FLAT    -> c.value().min(subtotal).setScale(2, RoundingMode.HALF_UP);
    };
    return new CouponApplication(c, discount, true, null);
}

// redeem — atomic increment with usage_limit guard, at order CONFIRMATION only
// (COD: at placement; ONLINE: inside the PAID transition transaction, LLD-3)
void redeem(Coupon coupon) {
    int rows = jdbc.update("""
        UPDATE coupons SET used_count = used_count + 1
        WHERE id = ? AND active = TRUE
          AND (usage_limit IS NULL OR used_count < usage_limit)""", coupon.id());
    if (rows == 0) throw new ApiException(422, "COUPON_EXHAUSTED", "...");
    // thrown inside the confirmation tx → order confirmation rolls back for COD;
    // for ONLINE the order still confirms but coupon_discount was locked at placement,
    // so redeem() for ONLINE logs + alerts instead of failing the webhook (business choice:
    // the customer already paid the discounted total).
}
```

**Postconditions:** `used_count ≤ usage_limit` always (the guarded UPDATE makes the check-and-increment atomic — no read-then-write race); `used_count` increments exactly once per placed order using the coupon (COD placement tx, or the exactly-once PAID block of LLD-3); `evaluate` has no side effects.

### LLD-5: Verified-purchase review guard

```java
@Transactional
ReviewDto create(Long userId, ReviewWriteRequest r) {
    // eligibility: user owns order r.orderId, order is DELIVERED or COD_SETTLED,
    // and the order contains a variant of product r.productId
    boolean eligible = orderRepo.existsByIdAndUserIdAndStatusIn(
            r.orderId(), userId, Set.of(DELIVERED, COD_SETTLED))
        && orderItemRepo.existsByOrderIdAndVariantProductId(r.orderId(), r.productId());
    if (!eligible) throw new ApiException(403, "REVIEW_NOT_ELIGIBLE", "...");

    try {
        return toDto(repo.save(newReview(userId, r)));    // status = PENDING
    } catch (DataIntegrityViolationException e) {         // uq_review_user_product_order
        throw new ApiException(409, "REVIEW_DUPLICATE", "...");
    }
}
```

**Postconditions:** every persisted review is backed by a delivered order of that user containing that product; at most one review per `(user, product, order)` (DB constraint is the last line of defense); new reviews are always `PENDING` and invisible publicly until approved.

### LLD-6: Product rating recompute

```java
@Transactional
void recompute(Long productId) {
    // count + avg over APPROVED reviews only; avg HALF_UP to 1 decimal
    RatingAgg agg = repo.aggregateApproved(productId);
    // SELECT count(*), coalesce(avg(rating), 0) FROM reviews
    //  WHERE product_id = ? AND status = 'APPROVED'
    BigDecimal avg = agg.count() == 0
        ? BigDecimal.ZERO.setScale(1)
        : agg.avg().setScale(1, RoundingMode.HALF_UP);
    productRepo.updateRating(productId, avg, agg.count());
}
```

Invoked inside the same transaction as every `moderate(...)` decision
(approve, reject, and reject-after-approve), so `products.avg_rating` /
`review_count` can never be observed inconsistent with the APPROVED set (P6).

### LLD-7: Pending-payment expiry job

```java
@Scheduled(fixedDelayString = "${avna.payment.expiry-scan-ms:300000}")
@Transactional
void expireStalePendingOrders() {
    // Set-based guarded UPDATE — safe under concurrent webhook confirmation:
    // a webhook that wins first makes the status predicate false here, and vice versa.
    int n = jdbc.update("""
        UPDATE orders SET status = 'EXPIRED'
        WHERE status = 'PENDING_PAYMENT'
          AND created_at < now() - make_interval(mins => ?)""",
        props.pendingTtlMin());                            // default 30
    if (n > 0) log.info("expired {} stale pending orders", n);
    // NO stock to release: stock is never decremented for unpaid ONLINE orders.
}
```

**Postconditions:** only `PENDING_PAYMENT` orders older than the TTL transition to `EXPIRED`; an order confirmed by a concurrently-arriving webhook or reconciliation poll is untouched (status predicate); `EXPIRED` orders always have `stock_decremented = FALSE` (P10). A late webhook or poll result for an `EXPIRED` order does not auto-confirm — it is logged for manual reconciliation (refund via dashboard/admin).

### LLD-8: Payment reconciliation polling job

The fallback confirmation path when webhooks are delayed, unregistered, or
lost. It never contains its own transition logic — it resolves the truth from
Razorpay's status-fetch APIs and delegates to the same guarded methods the
webhook handler uses (`confirmPaid`, `markFailed`, `markRefunded` of LLD-3).

```java
@Scheduled(fixedDelayString = "${avna.payment.reconcile-scan-ms:120000}")
void reconcilePendingPayments() {
    // Candidates: PENDING_PAYMENT orders whose payment row is still
    // CREATED or SIGNATURE_VERIFIED, old enough that the webhook has had
    // a fair head start (reconcile-min-age-sec, default 90s), and not yet
    // past expiry (the expiry job bounds the polling window).
    List<PendingCandidate> candidates = paymentRepo.findReconcilable(
        props.reconcileMinAgeSec(), props.pendingTtlMin());

    for (PendingCandidate c : candidates) {               // each in its OWN transaction
        List<RazorpayPayment> rps;
        try {
            rps = razorpayClient.fetchPaymentsForOrder(c.razorpayOrderId());
        } catch (Exception e) {
            log.warn("reconcile fetch failed for order {}", c.orderId(), e);
            continue;                                     // transient — next cycle retries
        }
        Optional<RazorpayPayment> captured = rps.stream()
            .filter(p -> "captured".equals(p.status())).findFirst();

        if (captured.isPresent()) {
            paymentService.confirmPaid(c.orderId(), CapturedPayment.from(captured.get()));
        } else if (!rps.isEmpty() && rps.stream().allMatch(p -> "failed".equals(p.status()))) {
            paymentService.markFailed(c.orderId());        // guarded → PAYMENT_FAILED
        }
        // else: no attempt yet / still authorized → no-op, poll again next cycle
    }
}

@Scheduled(fixedDelayString = "${avna.payment.reconcile-refund-scan-ms:300000}")
void reconcilePendingRefunds() {
    // Payments stuck in REFUND_PENDING whose refund.processed webhook never arrived.
    for (Payment p : paymentRepo.findByStatusAndRefundIdNotNull(REFUND_PENDING)) {
        RazorpayRefund r = razorpayClient.fetchRefund(p.razorpayRefundId());
        if ("processed".equals(r.status())) {
            paymentService.markRefunded(p.orderId(), RefundInfo.from(r)); // idempotent guarded UPDATE
        }
    }
}
```

**Preconditions:** each candidate is processed in its own transaction (one
failure never blocks the batch); the job never writes state derived from
anything other than a fresh Razorpay status-fetch response.

**Postconditions**
- The poll produces exactly the same terminal state the equivalent webhook
  would have produced: `confirmPaid` / `markFailed` / `markRefunded` are the
  single shared implementations, so the status-guarded update and the
  `stock_decremented` flag gate apply identically (P2 holds across paths).
- If the webhook and the poll race, first-writer-wins on the status predicate;
  the loser's guarded update matches zero rows and is a no-op — never a double
  stock decrement, double coupon redemption, or double notification.
- A poll observing "captured" for an order the expiry job already moved to
  `EXPIRED` does not confirm it (guard matches zero rows); it is logged for
  manual reconciliation, same as a late webhook (LLD-7).
- The webhook idempotency ledger is untouched by polling: a webhook arriving
  after a successful poll inserts its event id normally, then its guarded
  update no-ops. Poll cycles need no ledger — the status guards are the
  idempotency mechanism.
- No polling result is required for liveness of the happy path: with working
  webhooks the job finds no candidates past `reconcile-min-age-sec` most
  cycles (webhook wins first).

**Loop invariant (candidate loop):** after each iteration, every processed
candidate is either PAID (captured observed), PAYMENT_FAILED (all attempts
failed), unchanged (still pending or fetch error), or was already terminal —
and total observable side effects per order across all paths remain
exactly-once.

---

## Correctness Properties

Executable invariants for property-based testing (jqwik on the backend).
Each property references the design element it verifies. Requirement numbers
map to the ten work areas in the Overview (design-first workflow — exact
acceptance-criterion numbers are finalized when requirements are derived).

### Property 1: Order total formula invariant

**Validates: Requirements 1.1, 3.1** (Razorpay online payments — pricing; coupons — stacking)

**References: LLD-1.** For any generated cart (1–20 lines, prices
`0.01`–`99999.99`, qty 1–10), any valid coupon (PERCENT 0–100 or FLAT ≥ 0,
any `min_order`) or none, and any `mode ∈ {ONLINE, COD}`:
`total = subtotal − couponDiscount − prepaidDiscount + codFee` holds exactly
at 2dp; `0 ≤ couponDiscount ≤ subtotal`; `codFee = 0` for ONLINE;
`prepaidDiscount = 0` for COD; `total ≥ 0`; and the coupon discount is
computed from `subtotal`, not from the prepaid-discounted base.

### Property 2: Exactly-once stock decrement under duplicate/out-of-order events

**Validates: Requirements 1.2** (webhook-primary + polling-fallback confirmation, exactly-once)

**References: LLD-3, LLD-8.** For any order and any sequence of confirmation
attempts drawn from {verify, webhook(E1), webhook(E1) again, webhook(E2 same
payment), reconciliation-poll(captured)} in any order and multiplicity —
including webhook-only, poll-only (webhook never arrives), poll-then-webhook,
webhook-then-poll, and concurrent webhook+poll: total stock decremented for
each line equals exactly `qty` once the order is PAID — never 0 for a PAID
order, never 2×; coupon redemption and the confirmation notification likewise
occur exactly once.

### Property 3: Stock never negative under concurrent confirmations

**Validates: Requirements 1.3** (stock guard at confirmation, no overselling)

**References: LLD-3.** For any starting `stock_qty S ≥ 0` and any set of
concurrent confirmations with quantities `q_i`, the final stock is
`S − Σ(successful q_i) ≥ 0`; confirmations that would cross zero fail the
row-guard and are flagged, never applied partially below zero.

### Property 4: Coupon usage bound

**Validates: Requirements 3.2** (coupon usage limits and atomic redemption)

**References: LLD-4.** For any `usage_limit L ≥ 1` and any number `N ≥ L`
of concurrent redemption attempts, exactly `L` succeed and `used_count = L`
finally; `used_count` never exceeds `usage_limit`; a placed order increments
it exactly once (quotes never do).

### Property 5: State machine soundness

**Validates: Requirements 9.1** (order status machine completion, admin transitions)

**References: Order Status Machine transition rules table.** For every pair
`(from, to)` of statuses, `OrderStateMachine.canTransition(from, to)` returns
`true` iff the pair appears in the transition rules table; every other pair
throws `INVALID_STATUS_TRANSITION` (422) and leaves the order row unchanged.
The table in this document is the single source of truth for the test oracle.

### Property 6: Rating aggregate consistency

**Validates: Requirements 4.1, 4.2** (reviews moderation, denormalized rating recompute)

**References: LLD-6.** After any sequence of review creations and moderation
decisions, `products.review_count` equals the count of APPROVED reviews and
`products.avg_rating` equals their mean rounded HALF_UP to 1dp (0.0 when none).

### Property 7: GST is a component, never an addition

**Validates: Requirements 6.1** (GST invoicing, inclusive-price backout)

**References: LLD-1, `PricingUtil.inclusiveGstComponent`.** For any gross
`g > 0` and rate `r > 0`:
`inclusiveGstComponent(g, r) = g − g/(1 + r/100)` rounded HALF_UP 2dp;
`0 < gst < g`; and the order `total` is invariant under GST computation
(GST is broken out of, never added onto, the total).

### Property 8: Server-authoritative pricing

**Validates: Requirements 1.4, 2.1** (server-authoritative order creation; buy-now checkout)

**References: LLD-1.** For any client payload carrying arbitrary price
fields alongside `{variantId, qty}`, the persisted order's
`unit_selling_price`, `subtotal`, and `total` depend only on catalog data
and config — mutating client-supplied prices never changes any persisted
money field.

### Property 9: Bad webhook signature is inert

**Validates: Requirements 1.5** (HMAC signature verification on the webhook path)

**References: LLD-2, LLD-3.** For any webhook payload (including well-formed
`payment.captured` events for real pending orders) delivered with any
signature other than the correct HMAC: the response is 400, and no row in
`orders`, `payments`, `product_variants`, `coupons`, or
`processed_webhook_events` changes.

### Property 10: EXPIRED implies no stock movement

**Validates: Requirements 1.6** (scheduled expiry of stale pending orders)

**References: LLD-7, LLD-8.** For any interleaving of the expiry job,
webhook confirmations, and reconciliation polls, every order finishing in
`EXPIRED` has
`stock_decremented = FALSE` and all its variants' stock equals what it would
be had the order never existed; no order is both `EXPIRED` and `PAID`.

### Property 11: Webhook/poll path equivalence

**Validates: Requirements 1.2** (polling fallback converges with the webhook path)

**References: LLD-3, LLD-8.** For any ONLINE order and any true Razorpay-side
outcome `o ∈ {captured, failed, refund processed}`: confirming via webhook
only, via reconciliation poll only, or via both in either order yields an
identical final database state — same order status, `paid_at` set iff PAID,
same payment status, same stock levels, same coupon `used_count` — i.e. the
poll is observationally equivalent to the webhook it substitutes for.

---

## Error Handling

All errors use the existing `{code, message}` contract via `ApiException` +
`GlobalExceptionHandler`. New codes introduced by this spec:

| Code | HTTP | Where / condition | Recovery |
|---|---|---|---|
| `INVALID_STATUS_TRANSITION` | 422 | `OrderStateMachine.assertTransition` — any (from, to) pair not in the transition table | Admin picks a valid transition; order untouched |
| `COUPON_INVALID` | 400 | Unknown or inactive code at quote/placement | User corrects the code |
| `COUPON_EXPIRED` | 422 | Now outside `[valid_from, valid_to]` | Remove coupon and re-quote |
| `COUPON_MIN_ORDER` | 422 | `subtotal < min_order` | Add items or remove coupon |
| `COUPON_EXHAUSTED` | 422 | `used_count ≥ usage_limit` at evaluate, or the guarded increment matches 0 rows at redeem | Remove coupon; COD placement rolls back atomically |
| `PAYMENT_SIGNATURE_INVALID` | 400 | `POST /api/payments/verify` HMAC mismatch | Payment stays unconfirmed; the Razorpay-side status (webhook or reconciliation poll) remains the source of truth — a genuine capture still confirms the order |
| `PAYMENT_INIT_FAILED` | 502 | Razorpay Orders API failure after retry with exponential backoff (3 attempts) | Order remains `PENDING_PAYMENT` and re-payable; user sees a recoverable "payment couldn't start" and can retry |
| `WEBHOOK_SIGNATURE_INVALID` | 400 | Webhook HMAC mismatch — logged **and alerted**, payload never parsed/processed | None (potential attack signal); Razorpay does not retry 4xx |
| `REVIEW_NOT_ELIGIBLE` | 403 | No DELIVERED/COD_SETTLED order by this user containing this product | User can review only after delivery |
| `REVIEW_DUPLICATE` | 409 | `(user, product, order)` unique violation | Show existing review |
| `INVOICE_NOT_AVAILABLE` | 409 | Invoice requested for an unconfirmed order (before PAID/COD_CONFIRMED) | Available once confirmed |
| `ORDER_NOT_FOUND` | 404 | Order missing **or owned by another user** (invoice download, order detail) — cross-user access returns 404, not 403, to avoid ID enumeration | — |
| `COD_NOT_AVAILABLE` | 422 | COD total exceeds `avna.pricing.cod.max-order-total` | User switches to ONLINE |

**Webhook durability contract:** the handler returns 200 **only after** the
transaction commits durably. Any transient failure (DB down, lock timeout,
unexpected exception) rolls back everything — including the
`processed_webhook_events` insert — and returns 5xx, so Razorpay's retry
re-processes the event cleanly. Signature mismatches are the one case that
must return 400 (not 5xx): retrying a forged payload is pointless and 4xx
stops Razorpay retries.

**Razorpay API resilience:** `RazorpayClient` wraps order/refund creation
with retry + exponential backoff (e.g. 3 attempts, 200ms base, jitter).
Exhausted retries surface `PAYMENT_INIT_FAILED` (502) — the local order row
is kept so the customer can re-initiate payment without rebuilding the cart.
Status-fetch calls made by the reconciliation job (`fetchPaymentsForOrder`,
`fetchRefund`) do **not** retry within a cycle and never surface an API error:
a failed fetch is logged and the candidate is simply retried on the next
scheduled cycle — the job is inherently retry-shaped.

---

## Testing Strategy

Follows the established conventions: backend unit tests are JUnit 5 +
AssertJ; integration tests are Testcontainers `*IT` classes extending
`AbstractIntegrationTest` (`postgres:16-alpine`, no H2); frontend is
vitest + React Testing Library with **globals OFF** (each test file carries
`// @vitest-environment jsdom`, imports `@testing-library/jest-dom/vitest`,
and registers `afterEach(cleanup)`).

### Unit tests (JUnit 5 + AssertJ)

- **Pricing math (`OrderPricingServiceTest`)** — table-driven cases for every
  cart/coupon/mode combination in LLD-1: PERCENT and FLAT coupons, coupon >
  subtotal clamping, coupon-before-prepaid ordering, COD fee addition, COD
  cap rejection, 2dp HALF_UP rounding edges (e.g. `.005` cases).
- **Signature verification (`SignatureVerifierTest`)** — known Razorpay test
  vectors (fixed key secret + documented sample order/payment ids →
  precomputed HMAC); tamper cases (flipped hex char, wrong secret, empty
  signature, null inputs → false, never throw); asserts `MessageDigest.isEqual`
  usage indirectly via constant-time-safe null/length handling.
- **State machine (`OrderStateMachineTest`)** — exhaustive matrix over all
  status pairs asserting `canTransition` matches the transition rules table
  exactly (the table is transcribed into the test as the oracle).
- **Coupon evaluation (`CouponServiceTest`)** — validity windows (open-ended
  nulls), min-order boundary (`subtotal == min_order` passes), exhaustion
  boundary, PERCENT/FLAT discount math, code normalization.
- **GST backout** — already covered by `PricingUtilTest` (Phase 3); extended
  with coupon-adjusted gross cases.

### Integration tests (Testcontainers `*IT`)

- **Schema ITs** — one per migration V4–V8, mirroring `OrderSchemaIT`:
  tables/columns/constraints/indexes exist; `ddl-auto: validate` confirms
  entity mappings.
- **`PaymentFlowIT`** — place ONLINE order (mock `RazorpayClient` bean) →
  verify with a correctly signed payload → signed simulated
  `payment.captured` webhook → order PAID, stock decremented, coupon
  redeemed, payment CAPTURED.
- **`WebhookIdempotencyIT`** — same signed event delivered twice → one
  effect; verify-then-webhook and webhook-then-verify orderings → identical
  final state; `payment.failed` and `refund.processed` paths; bad-signature
  payload → 400 and zero row changes (P9 as an example test).
- **`ConcurrentStockIT`** — N threads confirming orders against limited
  stock → final stock ≥ 0, exactly `floor(S/q)` successes (P3).
- **`CouponRedemptionRaceIT`** — parallel placements with `usage_limit = L`
  → exactly L succeed, `used_count = L` (P4).
- **`ReviewModerationIT`** — verified-purchase guard (403 pre-delivery),
  duplicate (409), approve/reject → `avg_rating`/`review_count` recompute
  (P6 example cases).
- **`InvoiceAuthzIT`** — owner downloads own invoice (200, PDF bytes);
  another user's order → 404; unconfirmed order → 409.
- **`AdminOrderTransitionIT`** — every legal admin transition with side
  effects (SHIPPED requires `tracking_ref`, CANCELLED restores stock,
  COD_SETTLED stamps `cod_settled_at`); illegal transition → 422.
- **`ExpiryJobIT`** — stale PENDING_PAYMENT expires; fresh one does not;
  expired order has `stock_decremented = FALSE`; race with webhook (webhook
  first wins).
- **`PaymentReconciliationIT`** — mock `RazorpayClient.fetchPaymentsForOrder`:
  poll-only confirmation (no webhook ever delivered) → order PAID, stock
  decremented, coupon redeemed — final state identical to `PaymentFlowIT`'s
  webhook path (P11 example); poll-then-webhook and webhook-then-poll → one
  effect (P2); all-failed payments → PAYMENT_FAILED; fetch exception → order
  untouched, retried next cycle; captured observed for EXPIRED order → no
  transition, logged; `fetchRefund` "processed" for a REFUND_PENDING payment
  → order REFUNDED idempotently.
- **`ReportsIT`** — seeded orders across statuses → totals exclude
  CANCELLED/EXPIRED/PAYMENT_FAILED/REFUNDED; COD-vs-prepaid split sums match.

### Property-based tests (jqwik, test scope)

One `@Property` per Correctness Property P1–P11 where feasible in-JVM:
- P1, P5, P7, P8 as pure-logic jqwik properties (generators for carts,
  coupons, statuses, client payloads).
- P2, P3, P4, P9, P10, P11 as jqwik-driven `*IT` properties over Testcontainers
  (generated event/poll sequences and thread interleavings with bounded shrinking —
  P2 and P11 generators draw confirmation steps from both the webhook and
  reconciliation-poll alphabets),
  or as bounded-iteration integration tests where full PBT is impractical —
  each must reference its property number in the test name
  (e.g. `p2_stockDecrementedExactlyOnce`).

### Frontend (vitest + RTL, globals OFF)

- `CheckoutPage` ONLINE flow — mock `lib/razorpay.ts` (`openCheckout`
  resolves with payment id + signature) and API clients; assert place-order →
  modal → verify → navigate to confirmation; failure path leaves the order
  re-payable with an error toast.
- Coupon input — quote refetch on apply, discount line rendering, error
  codes (`COUPON_*`) surfaced inline.
- `AdminRoute` guard — non-admin redirected; admin renders.
- Admin pages — `OrdersAdmin` transitions (only legal targets offered, per
  the state machine table exposed by the API), `CouponsAdmin` CRUD,
  `ReviewsModeration` approve/reject, `ContentBlocksEditor` payload forms.
- Review form — visible only for delivered items; submit → pending notice.
- Each file: `// @vitest-environment jsdom`, `import '@testing-library/jest-dom/vitest'`,
  `afterEach(cleanup)` — no reliance on globals.

### Manual E2E (Razorpay test mode)

Happy-path online checkout (test UPI/cards), failed payment, abandoned
checkout → expiry, COD order, buy-now, coupon + prepaid discount stacking,
refund round-trip, webhook registration against the deployed URL, and a
webhook-disabled run (unregister the webhook, pay in test mode, confirm the
reconciliation poll transitions the order to PAID) — executed against the QA
environment with Razorpay test keys before go-live.

---

## Dependencies

| Dependency | Scope | Purpose / rationale |
|---|---|---|
| **OpenPDF** (`com.github.librepdf:openpdf`, pinned) | runtime | GST invoice PDF rendering — lightweight, LGPL/MPL, no headless browser |
| **Razorpay via plain `RestClient` wrapper** | runtime | `RazorpayClient` is a thin Spring `RestClient` wrapper over the Orders, Refunds, and status-fetch (order-payments / refund lookup) REST APIs rather than the official Java SDK — keeps secret handling explicit and confined to one class, avoids an extra transitive dependency surface, and makes the client trivially mockable in ITs |
| **jqwik** (pinned) | test | Property-based tests for P1–P11 |
| Razorpay **Checkout.js** | browser | Loaded from Razorpay's CDN at runtime by `lib/razorpay.ts`; never bundled; only the public `key_id` reaches the browser |

No other new runtime dependencies: HMAC-SHA256 uses the JDK (`javax.crypto.Mac`),
scheduling uses Spring's `@Scheduled`, JSON is Jackson (already present).
