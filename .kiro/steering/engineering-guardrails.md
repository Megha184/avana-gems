---
inclusion: always
---

# Avna Gems — Engineering Guardrails

These rules were distilled from a full code review of the v1-completion work. Each
rule exists because something concrete went wrong. Follow them for all backend
(Spring Boot, `com.avnagems.api`) and frontend (React/TS) work. When a rule and a
spec pseudocode conflict, the rule wins — and flag the conflict.

## 1. Money & irreversible side-effects: guard atomically, never SELECT-then-act

Any state change that triggers an **irreversible or external** effect — a Razorpay
refund/capture, a stock decrement, a coupon redemption, an order status flip — MUST
be gated by a single **atomic guarded UPDATE** (`UPDATE ... SET x WHERE <expected
precondition>`) and proceed only if it affected exactly one row (first-writer-wins).
Never `SELECT → check in Java → act`: under READ_COMMITTED two concurrent requests
both pass the check.

- **Why:** `PaymentService.refund` did SELECT → check `CAPTURED` → `createRefund` with
  no guard. An admin double-click refunded the customer **twice** (real money lost).
  `confirmPaid` and `cancelPaidOrder` already did it right — the pattern must be
  applied to **every** money mutation, especially refunds.
- **Pattern:** `int claimed = jdbc.update("UPDATE payments SET status='REFUND_PENDING'
  WHERE id=? AND status='CAPTURED'", id); if (claimed == 0) throw conflict;` — only the
  winner calls Razorpay.
- Send an **idempotency key** to external money APIs where supported.
- Do **not** call an external API (Razorpay) while inside a DB transaction holding row
  locks. Record intent, commit, then call / reconcile — otherwise a lock is held across
  network I/O (pool exhaustion) and a post-call rollback silently diverges from the
  provider. This is still an open minor in the current code.
- This mirrors a known production incident pattern (double-disbursal): whenever you
  remove or omit a double-action guard, treat it as the prime suspect.

## 2. One source of truth for every financial figure

A money figure (GST, discount, total) is computed **once** by the pricing engine and
**stored** on the order. Every downstream consumer — invoice, reports, emails — READS
the stored value or calls the **same shared function**. Never recompute a financial
figure on a different basis.

- **Why:** the invoice recomputed GST on the **pre-discount** line totals while the
  order stored GST on the **discount-adjusted** basis. Every discounted/COD order
  shipped a **legally wrong tax document** that disagreed with the order and the
  reports. Fix was to share `PricingUtil.discountScaledLineGst` and render the stored
  `order.gst_amount`.
- Corollary: printed/exported totals must **reconcile** — every component line
  (subtotal, coupon, prepaid, COD fee, GST) must sum to the stated total. The invoice
  had silently dropped the coupon line.

## 3. Requirements are authoritative; design pseudocode is not

When `requirements.md` and `design.md` (or its pseudocode) disagree, implement the
**requirement** and flag the conflict in the task — do not silently code the design.

- **Why:** `design.md` had one `evaluate()` that threw `COUPON_EXHAUSTED`; Kiro reused
  it for both quote and placement, so an exhausted coupon **422'd at quote time**,
  violating Req 3.10 ("compute the discount ... including when the usage limit is
  exhausted").
- **Quote and placement are different operations.** If the spec distinguishes them
  (evaluate-without-side-effects vs redeem-with-guard), do not collapse them into one
  method. Quote must never mutate state; placement owns the guarded redemption.

## 4. Fully implement each acceptance criterion — a log line is not persistence

If an AC says "persist", "record on the order", or "visible to admins", a
`log.error(...)` does **not** satisfy it. If the schema lacks a column, add a
forward-only migration — do not downgrade the AC to a log because it's convenient.

- **Why:** the oversell / coupon-redemption-failure "needs manual review" indicator
  was only logged. Req 1.3 required it on the order record for admins. Fix added a V9
  column + surfaced it on the admin DTO.
- Never accept an "intentionally NOT done / not mapped" comment as correct design —
  verify it against the requirement.

## 5. Never hand-roll security primitives

Use vetted libraries for sanitization, crypto, signature verification. No regex HTML
sanitizers, no home-grown comparisons.

- **Why:** the RICH_TEXT sanitizer used regexes and missed `<img src=x onerror=...>`
  (no leading space), `javascript:` URIs, `<object>/<embed>/<style>` — a stored-XSS
  bypass. Fixed with a jsoup `Safelist`.
- **Good example to keep:** webhook signature verification correctly uses
  `MessageDigest.isEqual` (constant-time) over the **raw request bytes** before any
  parsing, and fails closed on a missing/blank header. Keep this standard: verify
  signature first, over raw bytes, constant-time, fail closed.

## 6. Testing: cover money, authz, and concurrency — and never ship red or skipped

- Every money path, authorization path, and state transition needs a test. The
  invoice/review/content/report modules shipped with **zero tests**; refunds had **no
  concurrency test** and the double-refund bug sailed through.
- Do **not** mark a task done with its money-invariant property tests skipped
  (exactly-once stock, coupon usage bound, GST formula, webhook signatures). If you
  skip a test, say so loudly in the task — silent skipping reads as "covered."
- Never leave a failing test in the tree. `WebhookServiceTest` was left red by a
  **Mockito 5 varargs mis-stub**: `any()` is *greedy* for varargs (matches the whole
  `Object[]`), so `when(jdbc.update(anyString(), any(), any()))` never fired. Use a
  single `any(Object[].class)` for a varargs call; use `eq()` per element for verify.
- Prefer integration tests (Testcontainers) for anything touching SQL guards,
  transactions, or authz — unit mocks hide the row-lock behavior that matters most.

## 7. Frontend integrity and honesty

- **Never fabricate data.** No sample reviews, fake ratings, or mock records rendered
  as if real. Show real API data or an honest empty state. (A "Soulstar Echoes"
  section once rendered fake 5-star cards — do not do this.)
- **User-facing claims must branch on real state.** A confirmation banner said "your
  COD order is confirmed" for **online** orders too, and claimed "confirmed" before the
  payment webhook landed. Branch on `paymentMode`/`status`; never assert a money state
  the backend hasn't confirmed.
- **Reuse the shared API client.** `downloadInvoice` re-implemented `fetch` and lost
  the 401-refresh-retry every other call has. Extend the shared client (e.g.
  `fetchWithAuthRetry`) rather than bypassing it.
- **Never swallow errors silently.** `CartContext.add()` had an empty `catch {}` and
  `ProductPage` navigated to checkout regardless — a failed add sent the user onward
  with no item and no message. Return/throw failure and surface it.
- The client-side admin/role gate is **UX only**; real authorization is server-side.
  Comment it as such so no one relies on it for security.

## 8. Data, migrations, and config

- Migrations are **forward-only** and sequential (`V4`, `V5`, ... `V9`). Never edit an
  applied migration; add a new one.
- The `bank_transfer`-style lesson applies: know which module **owns** a schema before
  adding evolutions.
- Any config change must be applied to **all** environment files
  (`application.yml` + `application-dev/qa/prod.yml`), not just local.
- **GST rates in config are placeholders** (3% gemstone / 18% else) and are
  admin/CA-tunable — CONFIRM ACTUAL RATES WITH A CA before go-live. Route ops-tunable
  values through configuration, not hard-coded constants.

## 9. Keep the task ledger honest

`tasks.md` checkboxes drifted out of sync with the code (admin pages and
`OrderService.transition` were built but left unchecked; other pages were checked but
are "Coming soon" placeholders). Update the checkbox when the code actually lands, and
distinguish "route-wired placeholder" from "implemented." Reviewers must verify against
**code**, not checkboxes.

## 10. Code quality baseline

- Extract repeated string literals (error codes, keys) to constants.
- No redundant comments; comment the non-obvious *why*, not the *what*.
- Match surrounding style; keep services thread-safe (singletons hold no mutable
  request state).
