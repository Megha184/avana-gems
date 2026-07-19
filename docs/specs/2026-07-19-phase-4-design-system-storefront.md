# Phase 4 — Design System + Storefront Restyle (Avna Gems)

**Date:** 2026-07-19
**Status:** Approved (brainstorming complete)
**Depends on:** Phases 1–3 (auth, catalog, cart/orders/COD). Frontend: React 19 + Vite + TS.
**Design source:** User's Stitch export (a storefront product-page mockup) — the authoritative visual reference for tokens, typography, components, and voice.

---

## 1. Goal

Replace the current plain `catalog.css` styling layer with a **shared design system** ported from the Stitch mockup, and **restyle every existing storefront page** to it. Adopt the **full luxury-spiritual brand voice** ("Add to Ritual", "Soulstar Echoes", etc.). The next phase (admin UI) inherits this design system; Razorpay comes after.

**In scope:** design tokens, Tailwind build integration, fonts/icons, base components, restyle of all storefront pages + shared components, brand-voice copy pass.
**Out of scope (YAGNI):** admin UI (Phase 5), Razorpay/payment (Phase 6), backend changes, new features/pages, dark mode (the Stitch export defines a light palette only — see §7), the "Ask a Crystal Expert" chat FAB backend (render as a decorative/no-op link for now).

---

## 2. Technical approach: Tailwind integration

The Stitch export uses the Tailwind **CDN play script** (`cdn.tailwindcss.com`) + an inline `tailwind.config`. That is not production-grade (large, runtime-compiled, no purge). We will instead:

- Install Tailwind as a real Vite build dependency (`tailwindcss`, `postcss`, `autoprefixer`; `@tailwindcss/forms` + `@tailwindcss/container-queries` as used by the export), with `tailwind.config.js` + `postcss.config.js`.
- Port the export's `theme.extend` (colors, borderRadius, spacing, fontFamily, fontSize) **verbatim** into `tailwind.config.js` as the design tokens (see §3–§5).
- Add a single `@tailwind base; @tailwind components; @tailwind utilities;` entry (replacing the old `App.css`/`index.css`/`catalog.css` styling). Keep a small `@layer components`/`@layer utilities` block for the custom classes in §6.
- Load fonts + Material Symbols via `<link>` in `index.html` (Google Fonts): Playfair Display (500,600,700), Montserrat (400,600), Material Symbols Outlined.
- `catalog.css` is removed once its rules are superseded; imports updated.

Rationale: matches the payment-gateway/storage abstraction philosophy — the design lives in tokens (config), consumed by utility classes, so future palette/brand changes are config edits.

---

## 3. Color tokens (ported verbatim from the Stitch config)

Primary (gold): `primary #735c00`, `primary-container #d4af37`, `primary-fixed #ffe088`, `primary-fixed-dim #e9c349`, `on-primary #ffffff`, `on-primary-container #554300`, `on-primary-fixed #241a00`, `on-primary-fixed-variant #574500`.
Tertiary (purple): `tertiary #8333c6`, `tertiary-container #d29dff`, `tertiary-fixed #f1daff`, `tertiary-fixed-dim #dfb7ff`, `on-tertiary #ffffff`, `on-tertiary-container #6706ab`, `on-tertiary-fixed #2d004f`, `on-tertiary-fixed-variant #690bac`.
Secondary (neutral): `secondary #5d5f5f`, `secondary-container #dfe0e0`, `secondary-fixed #e2e2e2`, `secondary-fixed-dim #c6c6c7`, `on-secondary #ffffff`, `on-secondary-container #616363`, `on-secondary-fixed #1a1c1c`, `on-secondary-fixed-variant #454747`.
Surfaces: `surface #fcf9f8`, `background #fcf9f8`, `cream-bg #FDFCF9`, `pearl-white #FFFFFF`, `surface-bright #fcf9f8`, `surface-dim #dcd9d9`, `surface-container-lowest #ffffff`, `surface-container-low #f6f3f2`, `surface-container #f0eded`, `surface-container-high #eae7e7`, `surface-container-highest #e4e2e1`, `surface-variant #e4e2e1`.
Content/lines: `on-surface #1b1c1c`, `on-surface-variant #4d4635`, `on-background #1b1c1c`, `outline #7f7663`, `outline-variant #d0c5af`.
Status/misc: `error #ba1a1a`, `error-container #ffdad6`, `on-error #ffffff`, `on-error-container #93000a`, `emerald-accent #50C878`, `inverse-surface #303030`, `inverse-on-surface #f3f0ef`, `inverse-primary #e9c349`, `surface-tint #735c00`.

---

## 4. Typography

Families: `Playfair Display` (display/headline), `Montserrat` (body/labels).
Scale (name → size/line/weight):
- `display-lg` → 48px / 1.1 / 700, letter-spacing -0.02em (Playfair)
- `headline-lg` → 32px / 1.2 / 600 (Playfair); `headline-lg-mobile` → 28px / 1.2 / 600
- `headline-md` → 24px / 1.3 / 500 (Playfair)
- `body-lg` → 18px / 1.6 / 400 (Montserrat)
- `body-md` → 16px / 1.5 / 400 (Montserrat)
- `label-caps` → 12px / 1.0 / 600, letter-spacing 0.15em, UPPERCASE (Montserrat)

## 5. Spacing & radius

Spacing: `section-gap 120px`, `gutter 24px`, `margin-desktop 64px`, `margin-mobile 16px`, `unit 8px`.
Border radius: `DEFAULT 0.125rem`, `lg 0.25rem`, `xl 0.5rem`, `full 0.75rem` (note: the export's "full" is 0.75rem, a soft radius — not a pill; preserve verbatim).

---

## 6. Reusable components & custom utilities

Port these custom CSS bits (from the export's `<style>`) into `@layer`:
- `.ethereal-blur` — `backdrop-filter: blur(12px)` (frosted sticky header).
- `.energy-overlay` — `linear-gradient(135deg, rgba(131,51,198,.05), rgba(212,175,55,.05))`.
- `.thumbnail-active` — `border: 1px solid #735c00` (selected gallery thumb).
- `.hover-gold-grow:hover` — `transform: scale(1.02); box-shadow: 0 10px 40px rgba(115,92,0,.08)` (card hover).

Component inventory (React components to build/restyle as the shared kit):
- **StoreHeader** — fixed, `ethereal-blur` on `pearl-white/80`, centered "AVNA GEMS" brand (Playfair, tracking-widest, primary), label-caps nav links, icon buttons (search, cart w/ count badge, account/orders when authed). Material Symbols icons.
- **Footer** (new) — `inverse-surface` dark band, brand + tagline, Explore links (branded copy), newsletter form (visual only; no backend — non-submitting or inert).
- **Button** styles — primary (`bg-primary text-on-primary`, label-caps, tracking-widest, `active:scale-[0.98]`, shadow), secondary/outline (`border border-primary-container text-primary`). Disabled + sold-out states preserved.
- **ProductCard** — `aspect-[4/5]` image, `hover-gold-grow`/scale on hover, name (Playfair), price + strike-through MRP + % OFF badge, Sold Out badge, Rating stars (filled Material Symbols `star`).
- **Rating** — filled Material Symbols stars in `primary-container` gold.
- **Badge** — bordered label-caps pill (e.g. "RARE COLLECTION", "Selling Fast").
- **Accordion** (`<details>`/`<summary>`) — for product specs, single-open behavior.
- **Breadcrumbs**, **FAB** (decorative "Ask a Crystal Expert", inert for now).

---

## 7. Dark mode

The Stitch config sets `darkMode: "class"` but only ships a **light** palette (html has `class="light"`). We keep `darkMode: "class"` wired but ship light-only tokens for now; a dark palette is a future enhancement (also closes the Phase-2 "catalog.css light-only" note). Do NOT invent dark values.

---

## 8. Brand voice (full adoption)

Apply the luxury-spiritual voice across the storefront. Canonical replacements (extend consistently):
- "Add to Cart" → **"Add to Ritual"** (keep cart semantics; button acts on the cart).
- "Buy Now" → **"Set Your Intention"** (keep buy-now behavior).
- Reviews section → **"Soulstar Echoes"**; a reviewer badge → **"Verified Soulstar"**.
- Related/pairings → **"Complete the Ritual" / "Harmonize Your Field"**.
- Product story section → **"The Soul of the Stone"**.
- Footer links → **"Ethics & Sourcing", "Shipping & Returns", "Privacy Rituals", "Contact Sanctuary"**; newsletter → "Receive moon cycles & rare drops."
- Trust markers → "Ethically Sourced", "AA+ Grade Crystals", "Hand Crafted".

**Guardrail:** voice changes are **copy/UI only** — never rename API fields, routes, order statuses, or test-asserted data keys. Functional labels used by tests may need updating; update the test's expected text alongside the copy so behavior assertions still pass.

---

## 9. Pages to restyle (existing, all in `frontend/src`)

`HomePage` (hero + shop-by rails + best sellers + trust strip + testimonials/FAQ blocks per voice), `ListingPage` (collection/shop grid, filters, sort, pagination), `ProductPage` (gallery + thumbnails, info, benefits, specs accordion, "Soul of the Stone" story, "Complete the Ritual" related, "Soulstar Echoes" reviews-summary placeholder), `ProductCard`, `CartPage`, `CheckoutPage` (address, COD, ONLINE-disabled note, quote summary), `OrdersPage`, `OrderDetailPage` (+ `?placed=1` banner), `LoginPage`, `RegisterPage`, `StoreHeader`, `Rating`, new `Footer`. Reviews list/content is not built yet (future phase) — restyle only what exists; render tasteful placeholders where the mockup shows not-yet-built sections (reviews list), clearly non-functional.

---

## 10. Testing

- All existing vitest + RTL tests must keep passing; where a test asserts button/label text that the voice pass changes (e.g. "Add to Cart" → "Add to Ritual"), update the test's expected text in the same change (behavior assertions unchanged).
- RTL convention unchanged (globals OFF: `// @vitest-environment jsdom`, `@testing-library/jest-dom/vitest`, explicit `afterEach(cleanup)`).
- `npm run build` (tsc + vite, now with Tailwind/PostCSS) must be clean.
- Add a lightweight check that the design tokens/fonts are wired (e.g. a smoke test rendering a page and asserting a themed class is present) — keep minimal.
- Manual visual smoke against the Stitch mockup once built (browser).

---

## 11. Notes & risks

- **Voice ↔ tests coupling:** the biggest churn risk is renamed button text breaking RTL queries; every voice change to an interactive element must update its test in lockstep.
- **Token fidelity:** colors/fonts/spacing are copied verbatim from the export; do not "improve" values.
- **No backend changes** — this is purely the frontend styling layer + copy. Money/data still come from the existing APIs.
- **Reviews UI** referenced by the mockup is a future phase; only placeholders here.
