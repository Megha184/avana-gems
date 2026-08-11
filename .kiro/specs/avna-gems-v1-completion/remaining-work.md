---
inclusion: manual
---

# Avna Gems v1 — Remaining Work (Handoff to Kiro)

**Read `.kiro/steering/engineering-guardrails.md` first — it is `inclusion: always` and every rule
here is subordinate to it.** This file is the *what's left*; the guardrails are the *how*.

Branch: `phase-5/v1-completion` (local, unmerged — do NOT push, do NOT create a new branch).
Backend and frontend are green today (backend 192/192, frontend 132/132). Keep them green.

## ⚠ Environment split — READ THIS FIRST

**Kiro's environment has Node but NO Java 17 and NO Docker/Colima.** It therefore CANNOT compile
or test the backend (Spring Boot needs Java; the tests need Docker for Testcontainers). Work is
split into two tracks:

- **KIRO TRACK (frontend / Node only)** — everything Kiro can fully build AND verify itself. This is
  Task Group A's 7 admin pages (their backend endpoints already exist and are tested) plus the ops
  script in B. RTL tests mock the API layer, so no live backend is needed to verify these.
- **BACKEND TRACK (needs Java 17 + Colima — NOT Kiro)** — the one new backend endpoint (A3), the
  review minors (Group C), and the property tests (Group D). Kiro must **not** attempt these — it
  can't compile or run them. They are handled in the Java-capable environment (the `~/Desktop/...`
  checkout with the working toolchain).

**A3 is split across both tracks:** the inventory *endpoint* is backend-track and must land first;
the inventory *page* is Kiro-track and is blocked until the endpoint exists.

If Kiro is ever tempted to "just write the Java too" — don't. Untested backend code is exactly the
failure mode the guardrails exist to prevent. Leave backend tasks for the environment that can run them.

---

## KIRO TRACK

### Toolchain (Kiro can run these — Node only)

- Frontend test from `frontend/`:
  `NODE_OPTIONS=--no-experimental-webstorage node ./node_modules/vitest/vitest.mjs run`
- Frontend build: `node ./node_modules/vite/bin/vite.js build`
- If `node_modules` is broken (copied checkout): `rm -rf node_modules package-lock.json && npm install`.
- Do NOT run `sh mvnw` / any Java command — it will fail (no JDK) and that's expected, not a bug.
- `git config core.fileMode false` is already set.
- Commit on `phase-5/v1-completion` with trailer:
  `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`. Do not push.

### Conventions (mandatory)

- RTL test files: first line `// @vitest-environment jsdom`, then
  `import '@testing-library/jest-dom/vitest'`, explicit `afterEach(cleanup)`. Vitest globals are OFF —
  import `describe/it/expect/vi/afterEach` from `vitest`.
- Money is INR — use `formatInr`, never render `$`.
- Design system: Tailwind v3 + Stitch tokens (primary, primary-container, cream-bg, surface,
  font-headline-*, font-label-caps, material-symbols-outlined). Match the already-restyled pages
  (`ProductPage.tsx`, `CheckoutPage.tsx`, `OrderDetailPage.tsx`) and the one finished admin page
  (`admin/pages/CouponsAdmin.tsx`) for visual + structural consistency.
- UI copy may use brand voice; NEVER rename API fields/routes/params/statuses.
- **Never fabricate data** (guardrail 7): render real API data or an honest empty state.
- New network calls reuse the shared `fetchWithAuthRetry` (Bearer + 401-refresh-retry) — never
  hand-roll `fetch`. The `api/admin/*` clients already do this; call them, don't bypass them.

### Already done — wire to it, don't rebuild

- **Routing**: `App.tsx` already routes every admin page under `/admin` behind `AdminRoute` +
  `AdminLayout`. Pages exist as `Coming soon.` placeholders; you fill in bodies, not routes.
- **Frontend admin API clients (typed + unit-tested)** in `frontend/src/api/admin/`:
  - `orders.ts` → `listAdminOrders`, `getAdminOrder`, `transitionOrder`, `refundOrder`
  - `catalog.ts` → `createProduct`, `updateProduct`, `createCollection`, `updateCollection`
  - `reports.ts` → `getSalesTotals`, `getRevenueOverTime`, `getBestSellers`, `getCodVsPrepaid`
  - `reviews.ts` → `listReviews`, `moderateReview`
  - `content.ts` → `listContentBlocks`, `upsertContentBlock`, `deleteContentBlock`
  - `coupons.ts` → `createCoupon`, `listCoupons`, `updateCoupon`, `deactivateCoupon`
- The matching backend endpoints all exist and are integration-tested (you don't run them, but they're
  live when the app is deployed). `CouponsAdmin.tsx` is the reference page — copy its structure,
  loading/empty/error handling, and test shape.

### A1. OrdersAdmin.tsx + OrderDetailAdmin.tsx
- List: table via `listAdminOrders({status, paymentMode, page, size})`; filter controls; pagination;
  rows link to `/admin/orders/:id`. Empty state when zero rows.
- Detail: `getAdminOrder(id)` — items, amounts (subtotal, coupon, GST, total via `formatInr`), address
  snapshot, payment state, `needs_manual_review` flag + reason when set.
- Transition: render ONLY the server-provided `nextTransitions`; POST `transitionOrder(id, {toStatus})`;
  refresh on success. Do not invent transitions client-side (server state machine is authoritative).
- Refund: **full-refund only in v1**. Confirm dialog stating the amount; call `refundOrder(id)`. Surface
  the backend's 409 "refund already in progress" as a clear message, not a silent failure.

### A2. ProductsAdmin.tsx
- List existing products via the public catalog client (`api/catalog`) — there is no admin product-list
  endpoint and you don't need one. Create/edit via `createProduct` / `updateProduct`. Form fields must
  match `ProductWriteRequest` exactly; server validation is authoritative. Show success/error explicitly.

### A3-page. InventoryAdmin.tsx  🔒 BLOCKED on backend A3-endpoint
- Do NOT start until the backend inventory endpoint + its `adjustInventory` client fn exist (see
  Backend Track A3). Until then leave the page as an explicit "not yet available" state — do NOT
  fabricate stock numbers. Once the endpoint lands: show current stock per product/variant + an adjust
  control wired to `adjustInventory`; surface the negative-stock rejection clearly.

### A4. ReviewsModeration.tsx
- `listReviews({status, page})` with pending/approved filter; approve/reject via `moderateReview`.
  Optimistic update is fine but reconcile with the server response; surface moderation errors.

### A5. ContentBlocksEditor.tsx
- `listContentBlocks` → editable list; `upsertContentBlock` / `deleteContentBlock`. RICH_TEXT is
  sanitized server-side (jsoup) — do NOT add a client-side sanitizer; send raw HTML. Confirm on delete.

### A6. ReportsDashboard.tsx
- Date-range picker (default last 30 days). Render `getSalesTotals`, `getRevenueOverTime` (time series),
  `getBestSellers` (table), `getCodVsPrepaid` (split). `formatInr` for every money value. Do not
  recompute totals in the client (guardrail 2) — render what the endpoints return.

### B1. Idempotent Razorpay webhook-registration script (ops — Node/shell, no Java)
- A documented, re-runnable script that registers the webhook endpoint + events
  (`payment.captured`, `order.paid`, `payment.failed`, `refund.processed`) with Razorpay, keyed so a
  re-run updates rather than duplicates. Read keys from env/config — never commit live keys (guardrail 8).

### Definition of done — Kiro track
1. `vitest run` green for what you touched AND the full frontend suite still green; `vite build` clean.
2. Each new admin page has an RTL test covering real render + empty state + one error path (guardrail 6).
3. `tasks.md` checkbox updated to match what actually landed (guardrail 9).
4. Committed on `phase-5/v1-completion` with the co-author trailer. Do not push.

---

## BACKEND TRACK (NOT Kiro — needs Java 17 + Colima)

Handled in the Java-capable checkout. Test env:
```
JAVA_HOME=/opt/homebrew/opt/openjdk@17 \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock \
AVNA_JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n') \
sh mvnw test
```

### A3-endpoint. Inventory adjustment (unblocks InventoryAdmin.tsx)
- Add `POST /api/admin/products/{id}/inventory` (or a variants sub-resource if stock lives on
  `product_variants`) to set/adjust stock. **Guardrail 1**: atomic guarded
  `UPDATE ... WHERE stock + delta >= 0` returning row count; reject if 0 rows (never let stock go
  negative). Integration test the negative-stock guard AND admin-only authz. Then add `adjustInventory`
  to `api/admin/catalog.ts` so the frontend page can wire to it.

### Group C — review minors (small, independent)
1. Razorpay call inside a DB tx holding row locks (guardrail 1): record intent + commit, then call
   Razorpay and reconcile — don't hold a lock across network I/O.
2. Captured-amount defense-in-depth: on `payment.captured`, assert captured amount == order total;
   on mismatch alert-log + set `needs_manual_review` instead of silently confirming.
3. `block_key` length: schema/DTO caps at 80 but spec says 100 — reconcile (forward-only migration if
   widening; guardrail 8).
4. Invoice date: currently `created_at`; spec wants the **paid** date — use the confirmation timestamp.
5. Reviewable list can duplicate a product — de-duplicate so it appears once.

### Group D — test debt (Tier C)
- Un-skip and implement the money-invariant property tests (exactly-once stock decrement, coupon usage
  bound, GST formula, webhook signature), or if deferred, say so **loudly** in `tasks.md` (guardrail 6).

### Definition of done — backend track
1. `sh mvnw test` green for what you touched AND the full backend suite still green.
2. New money/authz/concurrency logic has a test (guardrail 6).
3. `tasks.md` updated (guardrail 9). Committed with the co-author trailer. Do not push.
