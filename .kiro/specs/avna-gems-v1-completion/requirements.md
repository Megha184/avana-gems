# Requirements Document

## Introduction

This document specifies the requirements for completing Avna Gems v1: taking the storefront from its current state (auth, catalog, COD cart/orders, restyled storefront — Phases 1–4, treated as a stable foundation) to the full v1 described in the master design spec. The completion work covers ten areas: Razorpay ONLINE payments, buy-now direct checkout, coupons, verified-purchase reviews, admin-editable content blocks, GST invoicing, the React admin panel, reports/analytics, completion of the order status machine, and deployment/configuration hardening.

All requirements assume the established conventions: endpoints under `/api/` (admin under `/api/admin/**`), forward-only Flyway migrations starting at V4, money as `NUMERIC(10,2)` rounded HALF_UP, GST-inclusive prices, the `{code, message}` error contract, and server-authoritative pricing.

## Glossary

- **Order_Service**: The backend service responsible for creating orders (cart checkout and buy-now) and orchestrating order status transitions.
- **Pricing_Engine**: The backend component (`OrderPricingService`) that computes the price breakdown (subtotal, coupon discount, prepaid discount, COD fee, GST component, total) for an order or quote.
- **Payment_Service**: The backend service that creates Razorpay orders, verifies payment signatures, processes webhooks, and initiates refunds.
- **Signature_Verifier**: The backend component that performs HMAC-SHA256 verification of Razorpay payment signatures and webhook signatures.
- **Webhook_Handler**: The Payment_Service entry point that processes Razorpay webhook events (`payment.captured`, `order.paid`, `payment.failed`, `refund.processed`) as the primary, but not sole, confirmation path for payment outcomes.
- **Reconciliation_Job**: The scheduled backend job that polls the Razorpay status-fetch APIs (payments for an order, refund by id) as the fallback confirmation path when webhook delivery is delayed, unregistered, or lost, converging on the same idempotent confirmation logic as the Webhook_Handler.
- **Expiry_Job**: The scheduled backend job that transitions stale PENDING_PAYMENT orders to EXPIRED.
- **Order_State_Machine**: The backend component that defines and enforces the set of allowed order status transitions.
- **Coupon_Service**: The backend service that evaluates coupon applicability, computes coupon discounts, redeems coupons, and provides admin coupon CRUD.
- **Review_Service**: The backend service that creates verified-purchase reviews, lists reviews, and supports admin moderation.
- **Rating_Recalculator**: The backend component that recomputes a product's denormalized `avg_rating` and `review_count` from APPROVED reviews.
- **Content_Service**: The backend service that serves published content blocks publicly and provides admin content-block CRUD.
- **Invoice_Service**: The backend service that renders GST invoice PDFs for confirmed orders.
- **Report_Service**: The backend service that computes sales totals, revenue over time, best sellers, and COD-vs-prepaid splits for admin dashboards.
- **Admin_Panel**: The role-gated React UI under `/admin/**` covering products, inventory, orders, coupons, reviews, content blocks, and reports.
- **Storefront**: The customer-facing React SPA (home, product, checkout, account, order pages).
- **Coupon_Discount**: The money amount subtracted from the subtotal as a result of an applied coupon (PERCENT or FLAT).
- **Prepaid_Discount**: The configured percentage discount applied to the couponed base for ONLINE payment mode.
- **COD_Fee**: The configured flat fee added for Cash-on-Delivery orders.
- **Couponed_Base**: The subtotal minus the Coupon_Discount.
- **Verified_Purchase**: The condition that a user owns an order in DELIVERED or COD_SETTLED status containing a variant of the reviewed product.
- **Idempotency_Ledger**: The `processed_webhook_events` table whose primary key on the webhook event id guarantees each webhook event is processed at most once.
- **Confirmed_Order**: An order in status PAID or COD_CONFIRMED, or any status reachable from those (FULFILLED, SHIPPED, DELIVERED, COD_SETTLED, REFUNDED).
- **Revenue_Recognized_Order**: An order counted in reports: PAID and beyond for ONLINE, COD_CONFIRMED and beyond for COD, excluding CANCELLED, EXPIRED, PAYMENT_FAILED, and REFUNDED.

## Requirements

### Requirement 1: Razorpay ONLINE Payment Processing

**User Story:** As a customer, I want to pay for my order online through Razorpay, so that I can complete my purchase with UPI, card, or netbanking and receive an immediate, reliable confirmation.

#### Acceptance Criteria

1. WHEN an order or quote is priced, THE Pricing_Engine SHALL compute `total = subtotal − Coupon_Discount − Prepaid_Discount + COD_Fee` with every money field at scale 2 rounded HALF_UP, where Prepaid_Discount is zero for COD mode and COD_Fee is zero for ONLINE mode.
2. WHEN a `payment.captured` or `order.paid` webhook event or a Reconciliation_Job poll observing a captured payment confirms an ONLINE order, THE Payment_Service SHALL transition the order from PENDING_PAYMENT to PAID using a status-guarded update whose predicate matches only orders currently in PENDING_PAYMENT status — an order in PAYMENT_FAILED SHALL NOT transition to PAID — and decrement stock for each order line exactly once per order, regardless of duplicate webhook deliveries, retries, the relative ordering of the browser verify call and webhook events, or whether confirmation arrives via the webhook, the reconciliation poll, or both in any interleaving.
3. WHEN stock is decremented at payment confirmation, THE Webhook_Handler SHALL apply a per-row guard so that a variant's `stock_qty` never becomes negative, and IF a line's guarded decrement matches zero rows, THEN THE Webhook_Handler SHALL persist a needs-manual-review indicator on the order record visible to admins and complete processing of the remaining lines and the webhook with HTTP 200.
4. WHEN an ONLINE order is created, THE Order_Service SHALL compute every persisted money field (unit selling price, subtotal, discounts, fees, total) exclusively from catalog data and server configuration read within the same transaction, ignoring any price values supplied by the client.
5. WHEN a webhook request is received, THE Signature_Verifier SHALL verify the HMAC-SHA256 signature of the exact raw request body against the configured webhook secret using a constant-time comparison, before any payload parsing or state change occurs.
6. WHEN a PENDING_PAYMENT order's age exceeds the configured pending TTL (default 30 minutes), THE Expiry_Job SHALL transition the order to EXPIRED using a status-guarded update within one job cycle, where the job runs at a fixed interval not exceeding 5 minutes, and THE Expiry_Job SHALL leave stock unchanged because stock is never decremented for unpaid ONLINE orders.
7. WHEN a customer places an ONLINE order, THE Order_Service SHALL persist the order with status PENDING_PAYMENT without decrementing stock, create a Razorpay order for the total amount in paise, persist exactly one payment record with status CREATED linked to the Razorpay order id, and return the order id, Razorpay order id, public key id, amount in paise, and currency to the client.
8. WHEN a customer submits a payment verification request to `POST /api/payments/verify`, THE Payment_Service SHALL verify the HMAC-SHA256 signature of `razorpayOrderId + "|" + razorpayPaymentId` against the key secret using a constant-time comparison, mark the payment SIGNATURE_VERIFIED as a provisional state upon success, and return HTTP 200 with the order's current status, where verification success SHALL NOT by itself transition the order to PAID.
9. IF a payment verification signature does not match, THEN THE Payment_Service SHALL return error code `PAYMENT_SIGNATURE_INVALID` with HTTP 400 and leave the order unconfirmed, with the Razorpay-side payment status, confirmed via webhook or reconciliation poll, remaining the source of truth for confirmation.
10. WHEN a webhook event is processed, THE Webhook_Handler SHALL record the event id in the Idempotency_Ledger via a single-row insert within the processing transaction, and IF the event id already exists in the Idempotency_Ledger, THEN THE Webhook_Handler SHALL return HTTP 200 without performing any further processing.
11. THE Webhook_Handler SHALL return HTTP 200 for a webhook event only after the processing transaction has committed durably, and IF processing fails before commit, THEN THE Webhook_Handler SHALL roll back all changes including the Idempotency_Ledger insert and return an HTTP 5xx status so that Razorpay retries the event.
12. IF a webhook request carries an invalid signature, THEN THE Webhook_Handler SHALL return error code `WEBHOOK_SIGNATURE_INVALID` with HTTP 400, log and alert on the mismatch, and leave every row in `orders`, `payments`, `product_variants`, `coupons`, and `processed_webhook_events` unchanged.
13. WHEN a `payment.failed` webhook event is processed for a PENDING_PAYMENT order, THE Webhook_Handler SHALL transition the order to PAYMENT_FAILED using a status-guarded update.
14. WHEN an admin initiates a refund on an order in PAID or DELIVERED status with a captured payment, THE Payment_Service SHALL create a refund through the Razorpay Refunds API, record the refund intent on the payment record, and respond with HTTP 202.
15. WHEN a `refund.processed` webhook event is processed, THE Webhook_Handler SHALL transition the order to REFUNDED idempotently and record the refund id and amount on the payment record.
16. IF the Razorpay order-creation API call fails after 3 retry attempts with exponential backoff (initial delay 1 second, doubling on each subsequent attempt), THEN THE Payment_Service SHALL return error code `PAYMENT_INIT_FAILED` with HTTP 502 and retain the local PENDING_PAYMENT order so the customer can re-initiate payment.
17. WHEN the PENDING_PAYMENT to PAID transition completes, THE Webhook_Handler SHALL set `paid_at`, flip the `stock_decremented` flag from false to true in a guarded update as the exactly-once gate for the stock decrement, perform the per-line stock decrements only when that guarded flag-flip update affects a row, and enqueue the order confirmation notification exactly once.
18. IF a webhook event or a Reconciliation_Job poll result confirming payment is received for an order already in EXPIRED status, THEN THE Payment_Service SHALL log the occurrence for manual reconciliation without transitioning the order to PAID.
19. THE Payment_Service SHALL fail application startup with a validation error when the Razorpay key id, key secret, or webhook secret configuration properties are blank.
20. THE Payment_Service SHALL expose only the public Razorpay key id to clients, keeping the key secret and webhook secret on the backend.
21. IF an admin initiates a refund on an order that is not in PAID or DELIVERED status, or the requested refund amount exceeds the captured amount minus previously refunded amounts, THEN THE Payment_Service SHALL return error code `REFUND_NOT_ALLOWED` with HTTP 409 and leave the order and payment records unchanged.
22. WHILE any PENDING_PAYMENT order with a payment in CREATED or SIGNATURE_VERIFIED status is older than the configured reconciliation minimum age (default 90 seconds), THE Reconciliation_Job SHALL poll the Razorpay payments status-fetch API for each such order on a scheduled scan running at a configurable interval (default 120 seconds).
23. WHEN a Reconciliation_Job poll observes a captured payment for a PENDING_PAYMENT order, THE Reconciliation_Job SHALL confirm the order through the same status-guarded PENDING_PAYMENT to PAID transition and `stock_decremented` flag gate used by the Webhook_Handler, so that the stock decrement and coupon redemption occur exactly once per order with first-writer-wins semantics between the webhook and poll paths.
24. WHEN a Reconciliation_Job poll observes that every payment fetched for a PENDING_PAYMENT order has failed, THE Reconciliation_Job SHALL transition the order to PAYMENT_FAILED using a status-guarded update.
25. WHILE any payment remains in REFUND_PENDING status with a recorded Razorpay refund id, THE Reconciliation_Job SHALL poll the Razorpay refund status-fetch API for that refund on a scheduled scan, and WHEN a poll reports the refund as processed, THE Reconciliation_Job SHALL apply the same idempotent REFUNDED transition and refund recording used by the Webhook_Handler.
26. IF a Razorpay status-fetch API call made by the Reconciliation_Job fails, THEN THE Reconciliation_Job SHALL log the failure and retry the affected order or refund on the next scan cycle, leaving every order and payment record unchanged and surfacing no error to any client.

### Requirement 2: Buy-Now Direct Checkout

**User Story:** As a customer, I want to buy a single product directly from the product page, so that I can complete a purchase without adding the item to my cart.

#### Acceptance Criteria

1. WHEN a customer submits a buy-now request with a variant id, quantity, address id, payment mode, and optional coupon code, THE Order_Service SHALL create an order containing only that variant line, computing every persisted money field (unit selling price, subtotal, discounts, fees, total) server-side using the same Pricing_Engine rules as cart checkout, exclusively from catalog data and server configuration, ignoring any price values supplied by the client.
2. WHEN a buy-now order uses payment mode COD, THE Order_Service SHALL confirm the order with status COD_CONFIRMED within the order placement transaction and decrement the variant's stock by the ordered quantity using a per-row guarded update so that `stock_qty` never becomes negative, matching cart-based COD checkout behaviour.
3. WHEN a buy-now order uses payment mode ONLINE, THE Order_Service SHALL create the order with status PENDING_PAYMENT without decrementing stock, and initiate the Razorpay payment flow identically to cart-based ONLINE checkout.
4. WHEN a buy-now request is processed, THE Order_Service SHALL leave the customer's cart contents unchanged regardless of whether the request succeeds or fails.
5. IF a buy-now request references a variant that does not exist or is inactive, or a quantity below 1, THEN THE Order_Service SHALL reject the request with a `{code, message}` error response and create no order.
6. IF the requested quantity exceeds the variant's available stock at placement time, THEN THE Order_Service SHALL reject the request with a `{code, message}` error response indicating insufficient stock, create no order, and leave `stock_qty` unchanged.
7. IF the address id does not exist or does not belong to the authenticated customer, THEN THE Order_Service SHALL reject the request with a `{code, message}` error response and create no order.
8. IF a supplied coupon code does not exist or is not applicable to the order per Coupon_Service evaluation, THEN THE Order_Service SHALL reject the request with a `{code, message}` error response and create no order.

### Requirement 3: Coupons

**User Story:** As a customer, I want to apply a coupon code at checkout, so that I receive the advertised discount on my order; and as an admin, I want to manage coupon codes, so that I can run promotions with controlled validity and usage.

#### Acceptance Criteria

1. WHEN a coupon is applied to an order or quote, THE Pricing_Engine SHALL subtract the Coupon_Discount from the subtotal before computing the Prepaid_Discount, so that the Prepaid_Discount percentage applies to the Couponed_Base rather than the raw subtotal.
2. WHEN an order using a coupon is confirmed (at placement for COD, at the PAID transition for ONLINE), THE Coupon_Service SHALL increment the coupon's `used_count` exactly once per order through an atomic guarded update that enforces `used_count` never exceeding `usage_limit`.
3. WHEN a coupon of type PERCENT is evaluated against a subtotal, THE Coupon_Service SHALL compute the Coupon_Discount as `subtotal × value ÷ 100` rounded HALF_UP to 2 decimal places.
4. WHEN a coupon of type FLAT is evaluated against a subtotal, THE Coupon_Service SHALL compute the Coupon_Discount as the smaller of the coupon value and the subtotal, so the Couponed_Base is never negative.
5. WHEN a coupon code is evaluated, THE Coupon_Service SHALL normalize the code to uppercase before lookup, and IF the normalized code does not match the pattern `^[A-Z0-9_-]{3,40}$`, THEN THE Coupon_Service SHALL return error code `COUPON_INVALID` with HTTP 400 without performing a lookup.
6. IF an evaluated coupon code is unknown or inactive, THEN THE Coupon_Service SHALL return error code `COUPON_INVALID` with HTTP 400.
7. IF the server's current UTC time is outside a coupon's `[valid_from, valid_to]` window (where a null bound is open-ended and both bounds are inclusive), THEN THE Coupon_Service SHALL return error code `COUPON_EXPIRED` with HTTP 422.
8. IF the order subtotal is less than a coupon's `min_order`, THEN THE Coupon_Service SHALL return error code `COUPON_MIN_ORDER` with HTTP 422.
9. IF a coupon's `used_count` has reached its `usage_limit` at order placement, or the guarded redemption update matches zero rows, THEN THE Coupon_Service SHALL return error code `COUPON_EXHAUSTED` with HTTP 422, and for COD placement THE Order_Service SHALL roll back the order atomically so that no order record, order lines, or stock changes persist.
10. WHEN a quote is computed with a coupon code, THE Coupon_Service SHALL evaluate the coupon and compute the resulting discount without modifying `used_count`, including when the coupon's usage limit is exhausted.
11. WHEN an admin creates or updates a coupon, THE Coupon_Service SHALL validate that a PERCENT value lies within 0 to 100 inclusive, that FLAT and PERCENT values are non-negative, that `min_order` and `usage_limit` are non-negative when provided, and that `valid_from` is not later than `valid_to` when both are provided; IF any validation fails, THEN THE Coupon_Service SHALL reject the request with HTTP 400 and an error message indicating the failing field, persisting no changes.
12. IF an admin creates or updates a coupon with a normalized code that already exists on another coupon, THEN THE Coupon_Service SHALL reject the request with an error indicating the code conflict and persist no changes.
13. THE Coupon_Service SHALL provide admin endpoints under `/api/admin/**` to create, list, update, and deactivate coupons.
14. WHEN an order or quote is submitted, THE Order_Service SHALL accept at most one coupon code per order or quote, and IF more than one coupon code is supplied, THEN THE Order_Service SHALL reject the request with HTTP 400.
15. WHEN an ONLINE order that locked a coupon discount at placement reaches the PAID transition and the coupon redemption guard matches zero rows, THE Coupon_Service SHALL flag the order's coupon exhaustion for admin review without failing the webhook, because the customer has already paid the discounted total.

### Requirement 4: Verified-Purchase Reviews

**User Story:** As a customer, I want to review products I have received, so that other shoppers can benefit from genuine, verified experiences; and as an admin, I want to moderate reviews before they appear publicly.

#### Acceptance Criteria

1. WHEN an admin approves or rejects a review, THE Review_Service SHALL transition the review from PENDING to APPROVED or REJECTED respectively, persist the moderation decision with a `moderated_at` timestamp, and THE Rating_Recalculator SHALL recompute the product's denormalized aggregates within the same transaction.
2. WHEN the Rating_Recalculator recomputes a product's aggregates, THE Rating_Recalculator SHALL set `review_count` to the count of APPROVED reviews for the product and `avg_rating` to their mean rounded HALF_UP to 1 decimal place, using 0.0 when no APPROVED reviews exist.
3. WHEN a customer submits a review, THE Review_Service SHALL create the review with status PENDING only when the customer satisfies Verified_Purchase for the referenced order and product.
4. IF a customer submits a review without satisfying Verified_Purchase, THEN THE Review_Service SHALL return error code `REVIEW_NOT_ELIGIBLE` with HTTP 403 and create no review record.
5. IF a customer submits a second review for the same (user, product, order) combination, THEN THE Review_Service SHALL return error code `REVIEW_DUPLICATE` with HTTP 409, backed by a database unique constraint.
6. WHEN a review is submitted, THE Review_Service SHALL accept only integer ratings between 1 and 5 inclusive and review text of at most 2000 characters.
7. IF a submitted review has a missing, non-integer, or out-of-range rating, or review text exceeding 2000 characters, THEN THE Review_Service SHALL return a `{code, message}` error response with HTTP 400 and create no review record.
8. WHEN a public request lists reviews for a product, THE Review_Service SHALL return only APPROVED reviews ordered newest first.
9. WHEN an authenticated customer requests their reviewable items, THE Review_Service SHALL return the order items from the customer's orders in DELIVERED or COD_SETTLED status that the customer has not yet reviewed.
10. THE Review_Service SHALL provide an admin moderation queue filterable by review status (PENDING, APPROVED, or REJECTED), paginated with a default page size of 20 and a maximum page size of 100.
11. WHEN the Storefront renders the "Soulstar Echoes" section on a product page, THE Storefront SHALL display the product's APPROVED reviews from the public reviews endpoint.
12. WHEN a customer views an item from an order in DELIVERED or COD_SETTLED status in their order history that they have not yet reviewed, THE Storefront SHALL present a review call-to-action for that item.
13. WHEN a customer submits a review, THE Storefront SHALL display a pending-moderation notice.

### Requirement 5: Content Blocks

**User Story:** As an admin, I want to edit the home page trust strip, testimonials, and FAQs without a code deployment, so that storefront marketing content stays current.

#### Acceptance Criteria

1. THE Content_Service SHALL store content blocks with a unique block key of at most 100 characters, a type restricted to TRUST_STRIP, TESTIMONIAL, FAQ, or RICH_TEXT, a JSONB payload, an integer sort order, and an active flag.
2. WHEN a public request is made to `GET /api/content/**`, THE Content_Service SHALL return only active content blocks, grouped by type and ordered by ascending sort order with ties broken by block key, without requiring authentication, and SHALL return an empty collection with HTTP 200 when no active content blocks exist.
3. WHEN an admin creates or updates a content block, THE Content_Service SHALL validate the payload shape against the block type — TRUST_STRIP items each with a non-empty icon and non-empty label, TESTIMONIAL with a non-empty author, non-empty quote, and integer rating between 1 and 5 inclusive, FAQ with a non-empty question and non-empty answer, RICH_TEXT with HTML from which script elements, iframe elements, and event-handler attributes have been removed — before persisting.
4. THE Content_Service SHALL provide admin endpoints under `/api/admin/**` to list all content blocks including inactive ones, upsert a content block by block key (creating the block when the key is absent and replacing its payload, sort order, and active flag when the key is present), and delete a content block.
5. WHEN the Storefront renders the home page, THE Storefront SHALL populate the trust strip, testimonials, and FAQ sections from the published content blocks endpoint.
6. IF a content block payload fails validation against its block type, THEN THE Content_Service SHALL return a `{code, message}` error response with HTTP 400 and persist no changes to the content block.
7. IF an admin requests deletion of a content block whose block key does not exist, THEN THE Content_Service SHALL return a `{code, message}` error response with HTTP 404.
8. IF the content blocks request fails or returns no active blocks for a section's type, THEN THE Storefront SHALL render the home page with that section omitted while displaying the remaining sections.

### Requirement 6: GST Invoicing

**User Story:** As a customer, I want to download a GST invoice for my confirmed order, so that I have a compliant tax document for my purchase.

#### Acceptance Criteria

1. WHEN an invoice is generated, THE Invoice_Service SHALL report GST as a component broken out of the GST-inclusive order total, computed per line as `gross − gross ÷ (1 + rate ÷ 100)` rounded HALF_UP to 2 decimal places, where `gross` is the line's GST-inclusive amount and `rate` is the GST rate recorded on the order line by the Pricing_Engine at order creation.
2. WHEN an invoice is generated, THE Invoice_Service SHALL set the invoice GST total to the sum of the per-line GST amounts and the invoice total to the stored order total.
3. WHEN a customer requests `GET /api/orders/{id}/invoice` for a Confirmed_Order the customer owns, THE Invoice_Service SHALL return a PDF document containing the order number, the invoice date, the business GSTIN and legal name from configuration, line items each with description, quantity, gross amount, GST rate, and GST amount, the GST breakout, and totals.
4. IF an invoice is requested for an existing order owned by the requester that is not a Confirmed_Order, THEN THE Invoice_Service SHALL return error code `INVOICE_NOT_AVAILABLE` with HTTP 409.
5. IF a customer requests an invoice for an order that does not exist or is owned by another user, THEN THE Invoice_Service SHALL return error code `ORDER_NOT_FOUND` with HTTP 404 without disclosing whether the order exists.
6. IF an unauthenticated request is made to `GET /api/orders/{id}/invoice`, THEN THE Invoice_Service SHALL return HTTP 401 without disclosing whether the order exists.
7. WHERE the requester holds the ADMIN role, THE Invoice_Service SHALL permit invoice download for any Confirmed_Order.
8. WHEN the same order's invoice is downloaded multiple times, THE Invoice_Service SHALL produce identical monetary values in every download.

### Requirement 7: Admin Panel

**User Story:** As an admin, I want a role-gated web UI over all administrative APIs, so that I can manage the catalog, orders, coupons, reviews, content, and reports without direct API calls.

#### Acceptance Criteria

1. WHEN an unauthenticated user navigates to any `/admin/**` route, THE Admin_Panel SHALL redirect the user to the login page, and WHEN an authenticated user whose role is not ADMIN navigates to any `/admin/**` route, THE Admin_Panel SHALL redirect the user to the Storefront home page without rendering any admin content or issuing any `/api/admin/**` request.
2. WHEN a user with the ADMIN role navigates to `/admin/**`, THE Admin_Panel SHALL render the admin layout with access to products, inventory, orders, coupons, review moderation, content blocks, and reports pages.
3. WHEN an admin views an order detail page, THE Admin_Panel SHALL offer only the status transitions that are legal from the order's current status according to the Order_State_Machine, and SHALL offer no transition controls for an order in a terminal status.
4. WHEN an admin performs any create, update, delete, or status-change action on products, inventory, orders, coupons, reviews, or content blocks in the Admin_Panel, THE Admin_Panel SHALL perform the mutation exclusively through the corresponding `/api/admin/**` endpoint and SHALL reflect the endpoint's response in the displayed data before the admin acts on that data again.
5. THE API SHALL grant access to endpoints under `/api/admin/**` only to requests that are both authenticated and hold the ADMIN role, returning HTTP 401 with a `{code, message}` error body for unauthenticated requests regardless of any role claim, and HTTP 403 with a `{code, message}` error body for authenticated requests lacking the ADMIN role.
6. WHEN an admin selects the FULFILLED to SHIPPED transition on an order, THE Admin_Panel SHALL require a non-empty tracking reference and courier before submitting the transition request.
7. IF an `/api/admin/**` request made by the Admin_Panel returns an error response, THEN THE Admin_Panel SHALL display the message from the `{code, message}` error body to the admin and SHALL preserve the admin's unsaved form input.

### Requirement 8: Reports and Analytics

**User Story:** As an admin, I want sales and revenue reports, so that I can track business performance from the admin dashboard.

#### Acceptance Criteria

1. WHEN a sales totals report is requested for a date range, THE Report_Service SHALL return the order count, the revenue computed as the sum of GST-inclusive order totals, the GST total, and the average order value computed as revenue divided by order count and rounded to 2 decimal places using HALF_UP rounding, all computed over Revenue_Recognized_Orders in that range.
2. WHEN a revenue-over-time report is requested for a date range and granularity of day, week, or month, THE Report_Service SHALL return exactly one revenue point for each period of the requested granularity within the date range, where each point is the sum of GST-inclusive order totals of Revenue_Recognized_Orders in that period and periods containing no Revenue_Recognized_Orders yield a value of 0.00.
3. WHEN a best-sellers report is requested for a date range, a ranking metric of quantity or revenue, and a limit between 1 and 100, THE Report_Service SHALL return products ranked in descending order by the requested metric among Revenue_Recognized_Orders, containing at most the requested limit of products.
4. WHEN a COD-versus-prepaid split report is requested for a date range, THE Report_Service SHALL return the order count and the revenue for each payment mode segmented over Revenue_Recognized_Orders in that range.
5. THE Report_Service SHALL exclude from revenue figures orders that reached CANCELLED, EXPIRED, or PAYMENT_FAILED before revenue recognition, and SHALL report revenue refunded after recognition separately from recognized revenue.
6. THE Report_Service SHALL expose all report endpoints under `/api/admin/reports/**`.
7. THE Report_Service SHALL determine whether a Revenue_Recognized_Order falls within a report date range using its revenue recognition timestamp: `paid_at` for ONLINE orders and the time of the transition to COD_CONFIRMED for COD orders.
8. IF a sales totals report is requested for a range containing zero Revenue_Recognized_Orders, THEN THE Report_Service SHALL return an average order value of 0.00.
9. IF a report request contains a date range whose start is after its end, a granularity other than day, week, or month, or a limit outside the range 1 to 100, THEN THE Report_Service SHALL return error code `REPORT_PARAMS_INVALID` with HTTP 400.

### Requirement 9: Order Status Machine Completion

**User Story:** As an admin, I want a complete, enforced order lifecycle, so that every order moves through valid states only and each transition applies its correct side effects.

#### Acceptance Criteria

1. THE Order_State_Machine SHALL permit exactly the following transitions and reject every other status pair: PENDING_PAYMENT to PAID, PAYMENT_FAILED, EXPIRED, or CANCELLED; COD_CONFIRMED to FULFILLED or CANCELLED; PAID to FULFILLED, CANCELLED, or REFUNDED; FULFILLED to SHIPPED or CANCELLED; SHIPPED to DELIVERED or RTO_RETURNED; DELIVERED to COD_SETTLED or REFUNDED.
2. IF a transition is requested for a status pair outside the permitted set, THEN THE Order_State_Machine SHALL return error code `INVALID_STATUS_TRANSITION` with HTTP 422 and leave the order unchanged.
3. WHEN an admin transitions an order from FULFILLED to SHIPPED, THE Order_Service SHALL require a non-blank tracking reference of at most 120 characters and a non-blank courier name of at most 120 characters, and persist both on the order.
4. WHEN an admin cancels a COD_CONFIRMED order, THE Order_Service SHALL restore the stock of every order line exactly once.
5. WHEN an admin cancels or refunds a PAID order, or cancels a FULFILLED ONLINE order, THE Order_Service SHALL initiate a Razorpay refund through the Payment_Service and restore the stock of every order line exactly once.
6. WHEN an admin transitions a SHIPPED COD order to RTO_RETURNED, THE Order_Service SHALL restore the stock of every order line exactly once and record the RTO timestamp.
7. WHEN an admin transitions a DELIVERED COD order to COD_SETTLED, THE Order_Service SHALL record the settlement timestamp on the order.
8. WHEN an admin-driven transition to CANCELLED, REFUNDED, RTO_RETURNED, or COD_SETTLED completes, THE Order_Service SHALL record the corresponding audit timestamp (`cancelled_at`, `refunded_at`, `rto_at`, or `cod_settled_at` respectively) on the order, set to the time the transition completed.
9. THE Order_Service SHALL provide admin endpoints under `/api/admin/**` to list orders filterable by order status and payment method (ONLINE or COD) with pagination using a default page size of 20 and a maximum page size of 100, to view the detail of a single order by order id, to request a status transition, and to request a refund.
10. IF a FULFILLED to SHIPPED transition request omits the tracking reference or courier, provides a blank value, or provides a value exceeding 120 characters, THEN THE Order_Service SHALL return an error response in the `{code, message}` contract with HTTP 400 and leave the order status, tracking reference, and courier unchanged.
11. IF the Razorpay refund initiation fails after 3 retry attempts, THEN THE Order_Service SHALL return an error code indicating refund initiation failure with HTTP 502 and leave the order status and the stock of every order line unchanged.
12. IF two transition requests for the same order are processed concurrently, THEN THE Order_State_Machine SHALL apply at most one of them via a status-guarded update, applying stock restoration, refund initiation, and audit timestamps at most once, and rejecting the other request with error code `INVALID_STATUS_TRANSITION` and HTTP 422.

### Requirement 10: Deployment and Configuration Hardening

**User Story:** As an operator, I want the production deployment hardened with TLS, per-environment configuration, and live payment keys, so that the store runs securely and reliably in production.

#### Acceptance Criteria

1. THE deployment SHALL serve all client traffic over HTTPS through an Nginx reverse proxy terminating TLS in front of the Spring Boot API, and WHEN a client sends a request over plain HTTP, THE deployment SHALL redirect the request to the equivalent HTTPS URL.
2. THE API SHALL source the Razorpay key id, key secret, and webhook secret from environment-specific configuration with distinct values per environment; test keys SHALL be permitted in production only before the first live customer payment is accepted, and WHEN the first live customer payment is accepted, THE production deployment SHALL use live Razorpay keys exclusively.
3. WHEN the application starts, THE API SHALL apply Flyway migrations V4 through V8 forward-only, with each migration verified by an integration test that asserts the expected tables, columns, and constraints introduced by that migration exist after startup.
4. THE API SHALL permit unauthenticated access only to public catalog reads, published content reads (`GET /api/content/**`), public product reviews, and the signature-verified webhook endpoint (`POST /api/payments/webhook`), while requiring authentication for all other endpoints and the ADMIN role for `/api/admin/**`.
5. THE deployment SHALL register the production webhook URL with Razorpay for the payment.captured, order.paid, payment.failed, and refund.processed event types so that these events are delivered to `POST /api/payments/webhook`.
6. IF the Razorpay key id, key secret, or webhook secret is missing from configuration at startup, THEN THE API SHALL abort startup before serving any requests, with an error indicating which configuration value is missing.
7. IF a Flyway migration fails during startup, THEN THE API SHALL abort startup and leave the database schema at the last successfully applied migration.
8. IF a request to an endpoint requiring authentication lacks valid authentication, THEN THE API SHALL reject the request with HTTP 401 and a `{code, message}` error response; IF an authenticated request without the ADMIN role targets `/api/admin/**`, THEN THE API SHALL reject the request with HTTP 403 and a `{code, message}` error response.
