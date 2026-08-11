# Avna Gems — E-commerce Platform Design

**Date:** 2026-07-15
**Status:** Approved (brainstorming complete)
**Stack:** Spring Boot (Java 21) + React (Vite) + PostgreSQL
**Market:** India only, INR
**Payments:** Razorpay (online) + Cash on Delivery with prepaid incentive
**References:** astrotalk.store, studdmuffyn.com/collections/crystals

---

## 1. Overview

Avna Gems is a D2C e-commerce website for selling crystals and crystal jewellery in India. Customers register, browse a merchandised catalog (by stone, purpose, zodiac), pay via Razorpay (UPI/cards/netbanking) or Cash on Delivery, and money from online payments settles automatically into the business bank account configured in the Razorpay dashboard (T+2). An admin panel covers products/inventory, orders, coupons, reviews moderation, content blocks, and basic reports.

**Key clarification on "bank integration":** the website never talks to a bank directly. Razorpay collects customer payments and settles the net amount to the configured bank account. The bank account is a one-time dashboard configuration (with KYC), not an API integration.

### Out of scope for v1 (YAGNI)
Multi-currency, wishlists, subscriptions, multi-warehouse inventory, shipping-aggregator API integration (manual courier booking in v1), mobile apps.

---

## 2. High-level architecture

```
[React SPA]  ──HTTPS──►  [Nginx]  ──►  [Spring Boot API]  ──►  [PostgreSQL]
   │                                        │
   │                                        ├──► Razorpay REST API (orders, refunds)
   ├──► Razorpay Checkout.js (browser)      ├──► S3-compatible object store (images)
                                            └──► Email/SMS provider (confirmations)

Razorpay ──webhook──► Spring Boot   (payment.captured = source of truth)
Razorpay ──settlement──► Business bank account (T+2, dashboard config)
```

- **Frontend:** React SPA (Vite). Storefront + admin under separate routes (`/admin/**`, role-gated). REST/JSON to backend. Loads Razorpay hosted `Checkout.js` for payment.
- **Backend:** Spring Boot monolith, layered modules: `auth`, `catalog`, `cart`, `order`, `payment`, `review`, `content`, `admin`. JWT auth.
- **DB:** PostgreSQL (Flyway migrations). Images in object storage; DB stores URLs.
- **Nginx:** serves React build, reverse-proxies `/api`, TLS via Let's Encrypt.

---

## 3. Modules

| Module | Responsibility |
|---|---|
| `auth` | Register/login (accounts required to purchase), JWT issue/refresh, roles `CUSTOMER`/`ADMIN`, BCrypt hashing |
| `catalog` | Products, variants, collections (stone/purpose/zodiac/curated), images, badges, stock, search/filter/sort, pagination |
| `cart` | Server-side cart per user; add/update/remove; server-side price recalculation |
| `order` | Order lifecycle (online + COD paths), buy-now, coupon application, GST breakout, addresses, invoice PDF |
| `payment` | Razorpay order creation, HMAC signature verification, webhook handling (idempotent), refunds, COD fee / prepaid discount logic |
| `review` | Verified-purchase reviews, ratings, admin moderation, denormalized avg/count on products |
| `content` | Admin-editable content blocks: trust strip, testimonials, FAQs, about/SEO copy |
| `admin` | Product/inventory CRUD, order management, coupons, review moderation, content blocks, reports |

---

## 4. Data model (key tables)

- `users` (id, name, email, phone, password_hash, role, created_at)
- `addresses` (id, user_id, line1/2, city, state, pincode, phone, is_default)
- `products` (id, name, slug, description, certification_label, selling_fast BOOLEAN, avg_rating, review_count, active)
- `product_variants` (id, product_id, label, **mrp**, **selling_price**, stock_qty, sku)
  — discount % is computed (`(mrp - selling_price)/mrp`), shown as a badge; independent of coupons
- `product_images` (id, product_id, url, sort_order)
- `collections` (id, name, slug, **collection_type** [STONE | PURPOSE | ZODIAC | CURATED], sort_order, active)
- `product_collections` (product_id, collection_id) — many-to-many; a product can be in "Rose Quartz", "Love", and "Taurus" simultaneously
- `carts` / `cart_items` (variant_id, qty)
- `orders` (id, user_id, status, **payment_mode** [ONLINE | COD], subtotal, discount, coupon_id, **cod_fee**, **prepaid_discount**, gst_amount, total, shipping_address JSON snapshot, created_at)
- `order_items` (id, order_id, variant_id, qty, unit_price, unit_mrp)
- `payments` (id, order_id, razorpay_order_id, razorpay_payment_id, amount, status, method, raw_payload JSONB)
- `coupons` (id, code, type [PERCENT | FLAT], value, min_order, valid_from, valid_to, usage_limit, used_count, active)
- `reviews` (id, user_id, product_id, order_id, rating 1–5, title, body, status [PENDING | APPROVED | REJECTED], created_at)
- `content_blocks` (id, key, type [TRUST_STRIP | TESTIMONIAL | FAQ | RICH_TEXT], payload JSONB, sort_order, active)

**Combos are ordinary products** — a combo ("Pyrite + Obsidian Bracelet Set") is a product with its own SKU, price, MRP, and stock. No bundle schema.

### Order status machine

```
CREATED ─► PENDING_PAYMENT ─► PAID ─► FULFILLED ─► SHIPPED ─► DELIVERED
   │            │                                     │
   │            └► PAYMENT_FAILED / EXPIRED           └► RTO_RETURNED (COD)
   └► (COD path) COD_CONFIRMED ─► FULFILLED ─► SHIPPED ─► DELIVERED ─► COD_SETTLED
Any pre-shipment state ─► CANCELLED;  PAID/DELIVERED ─► REFUNDED
```

- **Online:** order confirmed only on verified payment; stock decremented at `PAID`.
- **COD:** order confirmed immediately as `COD_CONFIRMED` (unpaid); stock decremented at confirmation; `COD_SETTLED` recorded when courier remits cash.

---

## 5. Payment design

### 5.1 Online payment (Razorpay) — server-authoritative flow

1. Customer clicks **Pay** → `POST /api/orders` (or `/api/orders/buy-now` for single-item direct checkout) → backend creates order in `PENDING_PAYMENT`, recomputing all prices server-side (client prices never trusted).
2. Backend calls Razorpay **Orders API** (amount in paise, INR) → stores `razorpay_order_id` in `payments`.
3. Backend returns `razorpay_order_id` + public `key_id` to the frontend.
4. Frontend opens **Razorpay Checkout** modal; customer pays via UPI/card/netbanking inside Razorpay's UI. Card/UPI data never touches our servers (keeps us out of PCI scope).
5. On success the browser receives `razorpay_payment_id` + `razorpay_signature` → posts to `POST /api/payments/verify`.
6. Backend verifies the **HMAC-SHA256 signature** with the key secret → provisionally `PAID`.
7. **Webhook is the source of truth:** Razorpay calls `POST /api/payments/webhook` (`payment.captured` / `order.paid`). Backend verifies the webhook signature and confirms the order **idempotently** (verify + webhook may both arrive, in any order). Stock is decremented and confirmation email/SMS sent exactly once, here.
8. Failure/abandonment → order stays `PENDING_PAYMENT`; a scheduled job expires stale orders (e.g. 30 min). Stock never decremented for unpaid online orders.

**Settlement:** Razorpay auto-settles captured payments (minus fees) to the configured bank account on T+2. No code involved; reconciliation via Razorpay dashboard/settlement reports.

**Refunds:** admin-initiated via Razorpay Refunds API; order → `REFUNDED`; webhook `refund.processed` confirms.

### 5.2 COD with prepaid incentive

- Checkout offers both modes. Pricing nudge, configurable in admin settings: **COD fee** (e.g. ₹50) added for COD, and/or **prepaid discount** (e.g. 5%) for online. Both amounts stored on the order.
- COD orders skip Razorpay entirely: confirmed as `COD_CONFIRMED`, stock decremented immediately.
- Guardrails against RTO abuse: COD disabled above a configurable order-total cap (e.g. ₹5,000) and per-pincode toggle; phone number required (already guaranteed — accounts required).
- Courier remittance is recorded manually in admin (`COD_SETTLED`) in v1.

### 5.3 Security

- Razorpay **key secret & webhook secret live only on the backend** (env/secrets file) — never in React.
- All totals recomputed server-side; signature checks on both verify and webhook paths; idempotent event processing keyed on `razorpay_payment_id`/event id.
- Stock guard at confirmation: `UPDATE ... SET stock_qty = stock_qty - ? WHERE stock_qty >= ?` (row-level, prevents overselling under concurrency).

---

## 6. Storefront UX (reference-driven)

- **Home:** hero, trust strip ("100% Natural & Authentic", "Lab Certified" — from `content_blocks`), Shop-by-Stone / Shop-by-Purpose / Shop-by-Zodiac collection rails, best sellers, testimonials, FAQs.
- **Product card:** image, name, **★ avg rating + review count**, **strike-through MRP + selling price + "N% OFF" badge**, `Selling Fast` / `Sold Out` badges (sold-out card stays visible, add disabled), **Add to Cart** + **Buy Now**.
- **Collection pages:** filter by collection/price/availability, sort (price, rating, newest), pagination ("Viewing 1–48 of N").
- **Product page:** image gallery, variant selector (size/weight), certification badge, description, reviews list, related products from shared collections.
- **Checkout:** address → payment mode choice (online vs COD, showing prepaid discount / COD fee) → Razorpay modal or COD confirm.
- **Account:** order history, order detail with status, review-writing on delivered items.

## 7. Admin panel (v1)

Product & variant CRUD (images, MRP/price, stock, collections, badges, certification) · Order list/detail with status transitions, COD settlement marking, refund trigger · Coupons CRUD · Review moderation queue · Content blocks editor · Reports: sales totals, revenue over time, best-sellers, COD-vs-prepaid split.

## 8. GST & invoicing

Prices GST-inclusive (retail norm); GST component broken out on order (rate per product category, e.g. 3% for gemstone jewellery / 18% otherwise — confirm rates with CA). PDF invoice per confirmed order (order no., GSTIN, line items, tax breakout).

## 9. Error handling

- Global `@ControllerAdvice` → consistent `{code, message}` JSON errors.
- Razorpay API failures → retry with backoff; user sees a recoverable "payment couldn't start"; order remains re-payable.
- Webhook handler returns 200 only after durable processing; signature mismatches are logged and alerted, never processed.
- Payment expiry job releases nothing (online stock isn't reserved pre-payment); COD cancellations restore stock.

## 10. Testing

- **Unit:** pricing (MRP/discount/coupon/COD fee/prepaid discount/GST), signature verification with known Razorpay test vectors, order state machine.
- **Integration:** checkout → payment against Razorpay **test mode**; Testcontainers PostgreSQL.
- **Webhook:** signed simulated payloads; idempotency (same event twice → one effect); out-of-order verify/webhook arrival.
- **E2E:** happy-path online checkout, failed payment, COD order, buy-now, coupon + prepaid discount stacking — via Razorpay test cards/UPI.

## 11. Deployment

Single cloud VM (AWS EC2 / DigitalOcean): Nginx (static React build + `/api` reverse proxy, Let's Encrypt TLS) + Spring Boot (systemd or Docker) + PostgreSQL (managed preferred, local acceptable for v1) + nightly DB backups. Secrets via env file with restricted permissions. Razorpay: live keys, webhook URL registered, bank account + KYC completed in dashboard. Config maintained per-environment (local/qa/production).

## 12. Reference-driven decisions log

| Decision | Driver |
|---|---|
| MRP + selling price on variants, computed % OFF badge | Both references merchandise entirely on strike-through discounts |
| Many-to-many typed collections instead of category tree | Astrotalk's Shop-by-Stone/Purpose/Zodiac/Planet navigation |
| Reviews in v1 (verified purchase, moderated) | Review counts on every Astrotalk card are the niche's core trust signal |
| Buy Now direct checkout | Studd Muffyn card-level BUY NOW |
| Sold Out / Selling Fast / certification badges | Both references |
| Combos as plain products | Both references sell combos as ordinary SKUs |
| Admin-editable content blocks | Trust strips, testimonials, FAQs on both references |
| COD with prepaid incentive | Standard Indian D2C pattern; conversion lever in this niche |
