# Phase 4 — Design System + Storefront Restyle Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the plain `catalog.css` styling with a shared Tailwind design system ported from the Stitch mockups, restyle every storefront page (+ one new static `/philosophy` page) to it, and adopt the full luxury-spiritual brand voice — with no backend changes.

**Architecture:** Introduce Tailwind v3 into the Vite build with the Stitch `tailwind.config` tokens (gold/purple palette, Playfair Display + Montserrat, custom spacing/radius) as the single source of truth, plus a small `@layer` of custom utilities. Each existing page/component is restyled to the matching Stitch reference; behaviour and data flow are unchanged (money still via `formatInr`, all data from existing Phase 1–3 APIs). Not-yet-built features the mockups depict (blog, reviews, AI matcher, search, wishlist, chat) render as static/decorative/inert.

**Tech Stack:** React 19 + Vite 8 + TypeScript + react-router-dom 7; vitest 4 + @testing-library/react (globals OFF); Tailwind CSS v3 + PostCSS + autoprefixer + `@tailwindcss/forms` + `@tailwindcss/container-queries`; Google Fonts (Playfair Display, Montserrat) + Material Symbols Outlined.

## Global Constraints

- **Spec:** `docs/specs/2026-07-19-phase-4-design-system-storefront.md` — read it; §3–§5 are the exact tokens, §8 the voice, §12 the mockup↔reality reconciliation. Every task inherits these.
- **No backend changes.** Frontend only. All data comes from existing APIs (`frontend/src/api/*`). Money is displayed with `formatInr` from `frontend/src/lib/format.ts` — never raw numbers, never `$`.
- **Tailwind v3** (not v4): `tailwind.config.js` + `postcss.config.js`. Port the Stitch `theme.extend` (colors/borderRadius/spacing/fontFamily/fontSize) **verbatim** (Task 1 has the full content). Do not "improve" token values.
- **RTL test convention (globals OFF):** every component/page test file starts with `// @vitest-environment jsdom`, imports `import '@testing-library/jest-dom/vitest'`, and calls `afterEach(cleanup)` (cleanup from `@testing-library/react`). Keep this.
- **Voice ↔ tests in lockstep:** when a voice change renames interactive text a test queries, update that test's expected string in the SAME task. Canonical voice mapping (apply consistently everywhere):
  - "Add to Cart" → **"Add to Ritual"**
  - "Buy Now" → **"Set Your Intention"**
  - "Proceed to checkout" → **"Begin the Ritual"**
  - "Place order (COD)" / place-order CTA → **"Seal the Ritual (COD)"**
  - Reviews section heading → **"Soulstar Echoes"**; related products → **"Complete the Ritual"**; product story → **"The Soul of the Stone"**; order history → keep "Orders" nav but page heading **"Your Rituals"**; confirmation banner → **"Thank you — your ritual is sealed. Your COD order is confirmed."**
  - Voice is **UI copy only** — NEVER rename API fields, routes, params, order-status strings, or non-UI data keys (§8 guardrail).
- **Money/behaviour unchanged:** restyle must not change what any page fetches, computes, or submits — only its markup/classes/copy. Existing behavioural assertions must still pass.
- **Decorative/inert (no backend, not faked as real):** blog, testimonials, "Find Your Stone" matcher, curator bio, consultation CTA, wishlist, avatar menu, chat FAB, newsletter, header search icon. Forms don't submit; such buttons are no-ops or link to existing pages (§12).
- **Images:** product/collection images come from real data (`product.images`, etc.). Decorative section images (hero, story, philosophy) use CSS backgrounds/gradients or the mockup's placeholder URLs; if using a remote placeholder URL, add `loading="lazy"` and an `alt`. Prefer gradient/solid backgrounds where an image isn't essential.
- **Per-page visual source:** the controller provides the matching Stitch mockup HTML as a reference file at dispatch (path given in each page task). Reproduce its layout/classes with the ported tokens; substitute real data + `formatInr` + voice per §12.
- Commit trailer on every commit: `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`.

---

## File Structure

**Create:**
- `frontend/tailwind.config.js`, `frontend/postcss.config.js` — Tailwind v3 config + tokens.
- `frontend/src/components/Footer.tsx` — new site footer.
- `frontend/src/pages/PhilosophyPage.tsx` (+ `PhilosophyPage.test.tsx`) — new static page.
- `frontend/src/components/Footer.test.tsx`, `frontend/src/components/StoreHeader.test.tsx` — light render tests (none exist today).

**Modify (restyle to tokens + voice):**
- `frontend/index.html` (fonts + Material Symbols links), `frontend/src/index.css` (Tailwind entry + `@layer` custom utilities), `frontend/src/main.tsx` (ensure only `index.css` global import), `frontend/src/App.tsx` (add `/philosophy` route, mount `<Footer/>`, drop `catalog.css` import at cleanup).
- `frontend/src/components/StoreHeader.tsx`, `Rating.tsx`, `ProductCard.tsx` (+ `ProductCard.test.tsx`), `AddressForm.tsx`.
- `frontend/src/pages/HomePage.tsx` (+ test), `ListingPage.tsx` (+ test), `ProductPage.tsx` (+ test), `CartPage.tsx`, `CheckoutPage.tsx` (+ test), `OrdersPage.tsx` (+ test), `OrderDetailPage.tsx`, `LoginPage.tsx`, `RegisterPage.tsx`.

**Delete (at cleanup, once superseded):**
- `frontend/src/components/catalog.css`, and `frontend/src/App.css` if confirmed unused.

---

## Task 1: Tailwind v3 + design-token foundation

**Files:**
- Modify: `frontend/package.json` (add devDeps)
- Create: `frontend/tailwind.config.js`, `frontend/postcss.config.js`
- Modify: `frontend/index.html`, `frontend/src/index.css`
- Test: `frontend/src/design-system.test.tsx` (create)

**Interfaces:**
- Produces: Tailwind utility classes for every token in the spec (e.g. `bg-primary`, `text-on-surface`, `font-display-lg text-display-lg`, `px-margin-desktop`, `py-section-gap`, `rounded-lg`), plus custom classes `.glass-effect`, `.energy-overlay`, `.hover-gold-grow`, `.thumbnail-active`, `.reveal-on-scroll`/`.reveal-on-scroll.visible`, `.pattern-bg`. Fonts `Playfair Display` + `Montserrat` + Material Symbols available globally.

- [ ] **Step 1: Install dependencies**

Run:
```bash
cd frontend && npm install -D tailwindcss@3 postcss autoprefixer @tailwindcss/forms @tailwindcss/container-queries
```
Expected: added to devDependencies, no errors.

- [ ] **Step 2: Create `postcss.config.js`**

```js
export default {
  plugins: {
    tailwindcss: {},
    autoprefixer: {},
  },
}
```

- [ ] **Step 3: Create `tailwind.config.js` (tokens ported verbatim from the Stitch export)**

```js
/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        error: '#ba1a1a', 'surface-tint': '#735c00', 'on-tertiary-container': '#6706ab',
        'primary-fixed-dim': '#e9c349', 'primary-fixed': '#ffe088', 'on-error-container': '#93000a',
        'surface-bright': '#fcf9f8', 'secondary-fixed-dim': '#c6c6c7', 'on-secondary-fixed': '#1a1c1c',
        secondary: '#5d5f5f', 'on-tertiary': '#ffffff', 'tertiary-fixed-dim': '#dfb7ff',
        'on-surface-variant': '#4d4635', 'on-primary-fixed': '#241a00', 'primary-container': '#d4af37',
        'cream-bg': '#FDFCF9', 'surface-container-lowest': '#ffffff', tertiary: '#8333c6',
        'surface-container-highest': '#e4e2e1', 'surface-container': '#f0eded', 'secondary-container': '#dfe0e0',
        'on-tertiary-fixed': '#2d004f', 'tertiary-fixed': '#f1daff', primary: '#735c00',
        'on-primary-fixed-variant': '#574500', 'on-tertiary-fixed-variant': '#690bac', 'on-background': '#1b1c1c',
        'on-primary-container': '#554300', 'pearl-white': '#FFFFFF', 'on-secondary-container': '#616363',
        'emerald-accent': '#50C878', 'surface-variant': '#e4e2e1', 'on-secondary-fixed-variant': '#454747',
        'on-surface': '#1b1c1c', 'error-container': '#ffdad6', 'outline-variant': '#d0c5af',
        'on-secondary': '#ffffff', surface: '#fcf9f8', background: '#fcf9f8', 'inverse-surface': '#303030',
        outline: '#7f7663', 'inverse-on-surface': '#f3f0ef', 'on-error': '#ffffff',
        'surface-container-low': '#f6f3f2', 'surface-dim': '#dcd9d9', 'secondary-fixed': '#e2e2e2',
        'on-primary': '#ffffff', 'tertiary-container': '#d29dff', 'inverse-primary': '#e9c349',
        'surface-container-high': '#eae7e7',
      },
      borderRadius: { DEFAULT: '0.125rem', lg: '0.25rem', xl: '0.5rem', full: '0.75rem' },
      spacing: { 'section-gap': '120px', unit: '8px', gutter: '24px', 'margin-desktop': '64px', 'margin-mobile': '16px' },
      fontFamily: {
        'body-lg': ['Montserrat', 'sans-serif'], 'headline-md': ['Playfair Display', 'serif'],
        'display-lg': ['Playfair Display', 'serif'], 'body-md': ['Montserrat', 'sans-serif'],
        'headline-lg': ['Playfair Display', 'serif'], 'label-caps': ['Montserrat', 'sans-serif'],
        'headline-lg-mobile': ['Playfair Display', 'serif'],
      },
      fontSize: {
        'body-lg': ['18px', { lineHeight: '1.6', fontWeight: '400' }],
        'headline-md': ['24px', { lineHeight: '1.3', fontWeight: '500' }],
        'display-lg': ['48px', { lineHeight: '1.1', letterSpacing: '-0.02em', fontWeight: '700' }],
        'body-md': ['16px', { lineHeight: '1.5', fontWeight: '400' }],
        'headline-lg': ['32px', { lineHeight: '1.2', fontWeight: '600' }],
        'label-caps': ['12px', { lineHeight: '1.0', letterSpacing: '0.15em', fontWeight: '600' }],
        'headline-lg-mobile': ['28px', { lineHeight: '1.2', fontWeight: '600' }],
      },
    },
  },
  plugins: [require('@tailwindcss/forms'), require('@tailwindcss/container-queries')],
}
```
Note: `require(...)` in an ESM config file works because Vite/PostCSS load the config in a CJS-compatible context; if the build errors on `require`, switch to `import forms from '@tailwindcss/forms'` at top and `plugins: [forms, containerQueries]`.

- [ ] **Step 4: Replace `frontend/src/index.css` with the Tailwind entry + custom utilities**

```css
@tailwind base;
@tailwind components;
@tailwind utilities;

@layer base {
  body {
    @apply bg-cream-bg text-on-surface font-body-md;
  }
  .material-symbols-outlined {
    font-variation-settings: 'FILL' 0, 'wght' 300, 'GRAD' 0, 'opsz' 24;
    vertical-align: middle;
  }
}

@layer utilities {
  .glass-effect { backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); }
  .energy-overlay { background: radial-gradient(circle at center, rgba(80,200,120,.1) 0%, transparent 70%); transition: opacity .5s ease; opacity: 0; }
  .product-card:hover .energy-overlay { opacity: 1; }
  .hover-gold-grow { transition: transform .3s, box-shadow .3s; }
  .hover-gold-grow:hover { transform: scale(1.02); box-shadow: 0 10px 40px rgba(115,92,0,.08); }
  .thumbnail-active { border: 1px solid #735c00; }
  .reveal-on-scroll { opacity: 0; transform: translateY(20px); transition: all .8s ease-out; }
  .reveal-on-scroll.visible { opacity: 1; transform: translateY(0); }
  .pattern-bg { background-color: #fbfbf9; background-image: radial-gradient(#d4af37 .5px, transparent .5px); background-size: 24px 24px; opacity: .15; }
}
```

- [ ] **Step 5: Add fonts + Material Symbols to `frontend/index.html`**

In `<head>` (after the viewport meta), add:
```html
<link rel="preconnect" href="https://fonts.googleapis.com" />
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
<link href="https://fonts.googleapis.com/css2?family=Montserrat:wght@400;600&family=Playfair+Display:wght@400;500;600;700&display=swap" rel="stylesheet" />
<link href="https://fonts.googleapis.com/css2?family=Material+Symbols+Outlined:opsz,wght,FILL,GRAD@20..48,100..700,0..1,-50..200&display=swap" rel="stylesheet" />
```
Also change `<title>frontend</title>` to `<title>Avna Gems — Jewelry for the Divine Soul</title>`.

- [ ] **Step 6: Ensure global CSS import is correct**

`frontend/src/main.tsx` already imports `./index.css` — keep it. Do NOT import `App.css` anywhere (leave `catalog.css` imported in `App.tsx` for now; later pages still use it until restyled — it is removed in Task 11).

- [ ] **Step 7: Write the design-system smoke test**

Create `frontend/src/design-system.test.tsx`:
```tsx
// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { afterEach, describe, it, expect } from 'vitest'
import { render, screen, cleanup } from '@testing-library/react'

afterEach(cleanup)

describe('design system', () => {
  it('applies themed utility classes to elements', () => {
    render(<button className="bg-primary text-on-primary font-label-caps">Add to Ritual</button>)
    const btn = screen.getByRole('button', { name: 'Add to Ritual' })
    expect(btn).toHaveClass('bg-primary')
    expect(btn).toHaveClass('font-label-caps')
  })
})
```
(This asserts class wiring compiles/renders; jsdom does not compute Tailwind CSS, so we assert class presence, not colors.)

- [ ] **Step 8: Run the smoke test + full suite + build**

Run: `cd frontend && npm test -- design-system.test.tsx` → PASS.
Run: `cd frontend && npm test` → all existing tests still PASS (behaviour unchanged).
Run: `cd frontend && npm run build` → tsc + vite build clean (Tailwind/PostCSS compiles; CSS emitted).

- [ ] **Step 9: Commit**

```bash
git add frontend/package.json frontend/package-lock.json frontend/tailwind.config.js frontend/postcss.config.js frontend/index.html frontend/src/index.css frontend/src/design-system.test.tsx
git commit -m "feat(web): Tailwind v3 design-system foundation with Stitch tokens

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 2: StoreHeader (glass nav) + Footer

**Files:**
- Modify: `frontend/src/components/StoreHeader.tsx`, `frontend/src/App.tsx`
- Create: `frontend/src/components/Footer.tsx`, `frontend/src/components/StoreHeader.test.tsx`, `frontend/src/components/Footer.test.tsx`
- Visual source (read at dispatch): `.superpowers/sdd/ref-home.html` (nav + footer markup) — controller provides.

**Interfaces:**
- Consumes: `useAuth()` (`frontend/src/auth/AuthContext` → `{ user }`), `useCart()` (`frontend/src/cart/CartContext` → `{ itemCount }`), react-router `Link`/`NavLink`.
- Produces: restyled `<StoreHeader/>`; new `<Footer/>` mounted in `App.tsx` after `<main>`.

- [ ] **Step 1: Write failing tests**

`StoreHeader.test.tsx` (jsdom/cleanup header): render inside `<MemoryRouter>` with mocked `useAuth`/`useCart`; assert the brand "AVNA GEMS" renders, a link to `/philosophy` labeled "Our Philosophy" exists, a link to `/shop` labeled "Collections" exists, a cart link to `/cart` exists, and when `useAuth` returns a user an "Orders" link (to `/orders`) renders (and does NOT when logged out). When `itemCount>0`, the cart control shows the count.
`Footer.test.tsx`: render `<Footer/>` in `<MemoryRouter>`; assert brand "AVNA GEMS", a "The Sanctuary" column with an "Ethics & Sourcing" link, and the "© ... Avna Gems" line render.

- [ ] **Step 2: Run to verify they fail**

Run: `cd frontend && npm test -- StoreHeader.test.tsx Footer.test.tsx`
Expected: FAIL (Footer missing; header lacks new links).

- [ ] **Step 3: Implement StoreHeader + Footer**

Restyle `StoreHeader` to the mockup's fixed glass nav (`fixed top-0 ... bg-pearl-white/80 backdrop-blur-md glass-effect border-b border-outline-variant/30`, centered brand in `font-headline-lg text-headline-lg tracking-widest text-primary`, `font-label-caps text-label-caps` nav links). Links: "Collections"→`/shop`, "Our Philosophy"→`/philosophy`; action icons via `<span className="material-symbols-outlined">` — `search` (decorative button, no handler), `shopping_bag`→`/cart` with a count badge when `itemCount>0`, and when authenticated an "Orders"→`/orders` link + logout, else a "Sign In"→`/login` link. Keep it responsive (mobile menu can be a simple stacked disclosure or the icons only). Create `Footer` per the mockup (dark `bg-surface-container-highest` band OR `bg-on-background text-white` per home ref; brand + tagline, "The Sanctuary" links [Ethics & Sourcing→`#`, Shipping & Returns→`#`, Privacy Rituals→`#`, Contact Sanctuary→`#`], "Collections" links [→`/shop`], an inert newsletter form, socials via Material Symbols, and the `© Avna Gems. Crafted for the Divine Soul.` line). Decorative links use `href="#"`; real ones use `Link`.

- [ ] **Step 4: Mount Footer + keep layout**

In `App.tsx`, render `<Footer/>` after `</main>` inside `<BrowserRouter>`. Keep `<StoreHeader/>` above `<main>`. (The `/philosophy` route is added in Task 5.)

- [ ] **Step 5: Run to verify pass + suite**

Run: `cd frontend && npm test -- StoreHeader.test.tsx Footer.test.tsx` → PASS.
Run: `cd frontend && npm test` → all PASS.

- [ ] **Step 6: Commit**

```bash
git add frontend/src/components/StoreHeader.tsx frontend/src/components/Footer.tsx frontend/src/components/StoreHeader.test.tsx frontend/src/components/Footer.test.tsx frontend/src/App.tsx
git commit -m "feat(web): glass-nav header + site footer

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 3: Rating + ProductCard

**Files:**
- Modify: `frontend/src/components/Rating.tsx`, `frontend/src/components/ProductCard.tsx`, `frontend/src/components/ProductCard.test.tsx`
- Visual source (dispatch): `.superpowers/sdd/ref-listing.html` (product-card markup).

**Interfaces:**
- Consumes: `ProductSummary` (`frontend/src/api/catalog.ts` → `{ id, name, slug, mrp, sellingPrice, soldOut, avgRating, reviewCount, ... }` — confirm exact fields in the file), `formatInr`, `hasDiscount`/`discountPercent` from `frontend/src/lib/format.ts` (confirm names), react-router `Link`.
- Produces: restyled `<Rating value={number} count={number}/>` and `<ProductCard product={ProductSummary}/>` (props unchanged from current usage).

- [ ] **Step 1: Update the failing test**

In `ProductCard.test.tsx` (keep jsdom/cleanup header): keep all existing behavioural assertions (renders name, links to `/products/{slug}`, shows `formatInr` price, strike-through MRP + "% OFF" when discounted, "Sold Out" when soldOut). If any assertion queried old class/text that the restyle changes, update it to the new visible text. Add an assertion that the card links to the PDP (`/products/{slug}`) — reflecting the §12 decision that the card has no quick-add.

- [ ] **Step 2: Run to verify current state**

Run: `cd frontend && npm test -- ProductCard.test.tsx`
Expected: PASS or FAIL depending on edits — if you added a new assertion first, it FAILS until Step 3.

- [ ] **Step 3: Restyle Rating + ProductCard**

`Rating`: render `count` Material Symbols `star` glyphs filled to `value` in `text-primary-container` (use `style={{ fontVariationSettings: "'FILL' 1" }}` for filled, unfilled in `text-outline-variant`), with the numeric rating + `(reviewCount)` in `font-label-caps`. `ProductCard`: `<Link>` wrapper, `aspect-[4/5]` image container (`bg-surface-container-low`, `group` + `energy-overlay` overlay div + `hover-gold-grow`), optional intention/collection badge (`absolute top-3 left-3 ... font-label-caps`), Sold Out badge when `soldOut`, name in `font-headline-md`, price row = `formatInr(sellingPrice)` in `text-primary font-bold` + strike-through `formatInr(mrp)` + "N% OFF" when discounted, `<Rating/>`. Card links to `/products/{slug}` (no add-to-cart button — §12).

- [ ] **Step 4: Run to verify pass**

Run: `cd frontend && npm test -- ProductCard.test.tsx` → PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/Rating.tsx frontend/src/components/ProductCard.tsx frontend/src/components/ProductCard.test.tsx
git commit -m "feat(web): restyle Rating + ProductCard to design system

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 4: HomePage

**Files:**
- Modify: `frontend/src/pages/HomePage.tsx`, `frontend/src/pages/HomePage.test.tsx`
- Visual source (dispatch): `.superpowers/sdd/ref-home.html`.

**Interfaces:**
- Consumes: existing home data hooks/calls (`listCollections`, best-seller/product list — keep whatever HomePage already calls), `ProductCard`, `Link`, `formatInr`.
- Produces: restyled `<HomePage/>` (route unchanged).

- [ ] **Step 1: Update the test**

In `HomePage.test.tsx` (jsdom/cleanup): keep the existing data-driven assertions (rails render real collections/products from the mocked API). Update any heading/label text the restyle changes to the new visible copy (e.g. section headings "Sacred Curations", "Blessing of the Month"). Keep the existing `.catch`/cancelled-guard behaviour assertions if present.

- [ ] **Step 2: Run to verify state**

Run: `cd frontend && npm test -- HomePage.test.tsx` (FAILs on any new-copy assertion until Step 3).

- [ ] **Step 3: Restyle HomePage**

Reproduce the home mockup with tokens + real data: **hero** (headline "Avna Gems: Jewelry for the Divine Soul", subcopy, CTAs "Explore Collections"→`/shop` and "Our Philosophy"→`/philosophy`); **The Avna Story** (static copy + "Read Our Story"→`/philosophy`); **Sacred Curations** bento grid populated from real `listCollections` (link each to `/collections/{slug}`; render only as many tiles as there are collections — no empty boxes, §12); **Blessing of the Month** featured product from real data (a best-seller/first active product; INR price + strike-through; "Add to Ritual"—but with no variant id on the summary, this CTA links to the product's PDP, §12); **Gems & Soul** blog rail = static decorative cards; **Soulstars** testimonial = static; **Join the Soul Circle** newsletter = inert form (no submit). Keep the page's existing fetch resilience (`.catch`, cancelled guard, `Promise.all`).

- [ ] **Step 4: Run to verify pass + suite**

Run: `cd frontend && npm test -- HomePage.test.tsx` → PASS; then `npm test` → all PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/HomePage.tsx frontend/src/pages/HomePage.test.tsx
git commit -m "feat(web): restyle home page (hero, curations, blessing, static rails)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 5: PhilosophyPage (new static) + route

**Files:**
- Create: `frontend/src/pages/PhilosophyPage.tsx`, `frontend/src/pages/PhilosophyPage.test.tsx`
- Modify: `frontend/src/App.tsx` (add route)
- Visual source (dispatch): `.superpowers/sdd/ref-philosophy.html`.

**Interfaces:**
- Produces: `<PhilosophyPage/>` at route `/philosophy` (public).

- [ ] **Step 1: Write the failing test**

`PhilosophyPage.test.tsx` (jsdom/cleanup): render in `<MemoryRouter>`; assert the hero "From Earth to Soul" heading, the four process-stage headings ("Ethical Sourcing", "Sacred Cleansing", "Divine Design", "Soul Blessing"), and a "Conscious Luxury" section render.

- [ ] **Step 2: Run to verify fail**

Run: `cd frontend && npm test -- PhilosophyPage.test.tsx`
Expected: FAIL (module missing).

- [ ] **Step 3: Implement PhilosophyPage + route**

Build the static page from the philosophy mockup with tokens: split "From Earth to Soul" hero; "Alchemy of Intention" four-stage process (the four headings above, numbered); "Meet the Curator" static bio; "Conscious Luxury" sustainability trio (Earth-First Materials / Human Centric / Circular Life, Material Symbols icons); "Find Your Stone" intention tiles rendered as links to `/shop` (the "AI matcher" is decorative — §12). All static content, `formatInr` n/a. Add `<Route path="/philosophy" element={<PhilosophyPage />} />` to `App.tsx` (public, outside `ProtectedRoute`).

- [ ] **Step 4: Run to verify pass**

Run: `cd frontend && npm test -- PhilosophyPage.test.tsx` → PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/PhilosophyPage.tsx frontend/src/pages/PhilosophyPage.test.tsx frontend/src/App.tsx
git commit -m "feat(web): add static Our Philosophy page

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 6: ListingPage

**Files:**
- Modify: `frontend/src/pages/ListingPage.tsx`, `frontend/src/pages/ListingPage.test.tsx`
- Visual source (dispatch): `.superpowers/sdd/ref-listing.html`.

**Interfaces:**
- Consumes: existing listing data (dual-mode `/shop` + `/collections/:slug`: `listProducts`/`getCollection` with `sort`/`page`/`size`/`minPrice`/`maxPrice`/`inStock`), `ProductCard`, `PageResponse`.
- Produces: restyled `<ListingPage/>` (routes + URL-driven state unchanged).

- [ ] **Step 1: Update the test**

In `ListingPage.test.tsx` (jsdom/cleanup): keep ALL existing behavioural assertions (URL-driven sort/filter/pagination, in-stock checkbox hidden on collection pages per Phase 2, product grid renders from mocked API, "Showing X of N" count, race guard). Update only text/labels the restyle changes.

- [ ] **Step 2: Run to verify state**

Run: `cd frontend && npm test -- ListingPage.test.tsx` (FAILs on changed-copy assertions until Step 3).

- [ ] **Step 3: Restyle ListingPage**

Reproduce the listing mockup: category header with `pattern-bg`; a **sidebar** styled per mockup but wired to the REAL controls only — collection facets (link to `/collections/{slug}` for the typed collections the page already knows, or the existing collection filter), price range, in-stock checkbox (hidden when a collection slug is present — preserve Phase 2 behaviour), and the sort `<select>` (existing options). The mockup's Chakra/"Energy Centers" facet has **no backend** → render as visual-only disabled chips OR omit (§12); do not add filter params the API doesn't accept. Product grid of `<ProductCard/>`; "Showing X of N"; pagination controls (existing page state). Prices via `formatInr` (ignore mockup `$`).

- [ ] **Step 4: Run to verify pass + suite**

Run: `cd frontend && npm test -- ListingPage.test.tsx` → PASS; `npm test` → all PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/ListingPage.tsx frontend/src/pages/ListingPage.test.tsx
git commit -m "feat(web): restyle listing page (category header, sidebar facets, grid, pagination)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 7: ProductPage

**Files:**
- Modify: `frontend/src/pages/ProductPage.tsx`, `frontend/src/pages/ProductPage.test.tsx`
- Visual source (dispatch): `.superpowers/sdd/ref-product.html`.

**Interfaces:**
- Consumes: `getProduct(slug)` → `ProductDetail` (variants, images, collections), `useCart().add`, `useAuth`, `useNavigate`, `formatInr`, `Rating`.
- Produces: restyled `<ProductPage/>` (behaviour unchanged: variant select, login-gated add/buy, sold-out disabling, related, 404).

- [ ] **Step 1: Update the test**

In `ProductPage.test.tsx` (jsdom/cleanup): keep ALL behaviour assertions but update the CTA text queries to the voice: Add-to-Cart button is now **"Add to Ritual"** (assert clicking it calls `add(selectedVariantId, qty)` when authed; navigates to `/login?redirect=...` and does NOT call `add` when unauthenticated), Buy-Now is **"Set Your Intention"** (adds then navigates to `/checkout`). Keep sold-out-disables-button and 404 assertions.

- [ ] **Step 2: Run to verify fail**

Run: `cd frontend && npm test -- ProductPage.test.tsx`
Expected: FAIL (button text changed to voice not yet in component).

- [ ] **Step 3: Restyle ProductPage**

Reproduce the product mockup with tokens + real data: gallery (main image + `thumbnail-active` thumbnails from `product.images`), info column (collection badge, name `font-headline-lg`, `formatInr(sellingPrice)` + strike-through MRP + "% OFF", benefits list with Material Symbols, variant selector), CTAs **"Add to Ritual"** (primary) + **"Set Your Intention"** (secondary) — same handlers/guards as Phase 3 (login gate, sold-out disabled), trust icons row, **"The Soul of the Stone"** story section (from `product.description`/static framing), specs **accordion** (`<details>`), **"Complete the Ritual"** related products (real, from shared collections) as `<ProductCard/>`s, and a **"Soulstar Echoes"** reviews summary placeholder (static — reviews not built, §12). Keep the 404 "Product not found" path.

- [ ] **Step 4: Run to verify pass + suite**

Run: `cd frontend && npm test -- ProductPage.test.tsx` → PASS; `npm test` → all PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/ProductPage.tsx frontend/src/pages/ProductPage.test.tsx
git commit -m "feat(web): restyle product page (gallery, story, accordion, related, voice CTAs)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 8: CartPage + CheckoutPage

**Files:**
- Modify: `frontend/src/pages/CartPage.tsx`, `frontend/src/pages/CheckoutPage.tsx`, `frontend/src/components/AddressForm.tsx`, `frontend/src/pages/CheckoutPage.test.tsx`
- Visual source (dispatch): tokens + the product/home refs for component styling (no dedicated cart mockup — apply the system consistently).

**Interfaces:**
- Consumes: `useCart`, orders API (`listAddresses/createAddress/getQuote/placeOrder`), `formatInr`, `ApiClientError`.
- Produces: restyled cart/checkout (behaviour unchanged from Phase 3, incl. ONLINE-disabled, codAllowed handling, refresh-after-order).

- [ ] **Step 1: Update the test**

In `CheckoutPage.test.tsx` (jsdom/cleanup): keep ALL Phase-3 behaviour assertions (quote summary shows COD fee + total via formatInr; place-order calls `placeOrder(addressId,'COD')` then navigates to `/orders/{id}`; ONLINE disabled; refresh called; codAllowed=false disables). Update the place-order button query to the voice text **"Seal the Ritual (COD)"** and the proceed/checkout link text as applicable ("Begin the Ritual").

- [ ] **Step 2: Run to verify fail**

Run: `cd frontend && npm test -- CheckoutPage.test.tsx`
Expected: FAIL (voice text not yet applied).

- [ ] **Step 3: Restyle Cart + Checkout + AddressForm**

Restyle `CartPage` (line items with qty steppers → `useCart().update`, remove → `remove`, subtotal via `formatInr`, empty state → link to `/shop`, "Begin the Ritual"→`/checkout`), `CheckoutPage` (address list/select + `AddressForm`; payment mode COD selectable, ONLINE disabled "Coming soon"; quote summary subtotal/"GST (incl.)"/COD fee/total via `formatInr`; **"Seal the Ritual (COD)"** button; inline `ApiClientError` messages; codAllowed=false note+disable; `await refresh()` after order then navigate to `/orders/{id}?placed=1`), and `AddressForm` (token-styled inputs, `@tailwindcss/forms`). Behaviour identical to Phase 3.

- [ ] **Step 4: Run to verify pass + suite**

Run: `cd frontend && npm test -- CheckoutPage.test.tsx` → PASS; `npm test` → all PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/CartPage.tsx frontend/src/pages/CheckoutPage.tsx frontend/src/components/AddressForm.tsx frontend/src/pages/CheckoutPage.test.tsx
git commit -m "feat(web): restyle cart + COD checkout (voice, design system)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 9: OrdersPage + OrderDetailPage

**Files:**
- Modify: `frontend/src/pages/OrdersPage.tsx`, `frontend/src/pages/OrderDetailPage.tsx`, `frontend/src/pages/OrdersPage.test.tsx`

**Interfaces:**
- Consumes: `listOrders/getOrder`, `formatInr`, `useSearchParams`.
- Produces: restyled orders history + detail (behaviour unchanged: error handling, `?placed=1` banner).

- [ ] **Step 1: Update the test**

In `OrdersPage.test.tsx` (jsdom/cleanup): keep assertions (two summaries render with `formatInr` totals + links to `/orders/{id}`; empty-state copy; error state when `listOrders` rejects). Update the page heading text query to **"Your Rituals"** and empty-state copy if changed.

- [ ] **Step 2: Run to verify fail**

Run: `cd frontend && npm test -- OrdersPage.test.tsx`
Expected: FAIL (heading text changed).

- [ ] **Step 3: Restyle Orders + OrderDetail**

`OrdersPage`: heading "Your Rituals", token-styled summary list/cards (id, readable date, status, `formatInr(total)`, item count) each linking to `/orders/{id}`; empty state; error message (keep the Phase-3 `.catch` fallback). `OrderDetailPage`: token-styled status, ship-to block, line items (via `formatInr`), price breakdown (subtotal / "GST (incl.)" / COD fee / total); the `?placed=1` banner text → **"Thank you — your ritual is sealed. Your COD order is confirmed."**; keep the not-found/error handling (404 vs generic) from Phase 3.

- [ ] **Step 4: Run to verify pass + suite**

Run: `cd frontend && npm test -- OrdersPage.test.tsx` → PASS; `npm test` → all PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/OrdersPage.tsx frontend/src/pages/OrderDetailPage.tsx frontend/src/pages/OrdersPage.test.tsx
git commit -m "feat(web): restyle order history + detail (voice, design system)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 10: LoginPage + RegisterPage

**Files:**
- Modify: `frontend/src/pages/LoginPage.tsx`, `frontend/src/pages/RegisterPage.tsx`

**Interfaces:**
- Consumes: `useAuth().login/register`, `useNavigate`, `useSearchParams` (for `?redirect=`), `ApiClientError`.
- Produces: restyled auth pages (behaviour unchanged: submit calls auth, redirect param honored, error shown).

- [ ] **Step 1: Confirm existing behaviour**

Check whether `LoginPage`/`RegisterPage` have tests (they may not). Run `cd frontend && npm test` to see the current green baseline. If tests exist that query specific text, preserve/adjust them.

- [ ] **Step 2: Restyle both pages**

Apply the token system: centered card on `bg-cream-bg`, `font-display-lg`/`font-headline-lg` heading, `@tailwindcss/forms` inputs, primary button (`bg-primary text-on-primary font-label-caps tracking-widest`), voice touches (e.g. Login heading "Enter the Sanctuary", Register "Begin Your Journey") — but keep field labels/inputs functional and any test-queried text updated in lockstep. Preserve the `?redirect=` handling and error display.

- [ ] **Step 3: Run suite + build**

Run: `cd frontend && npm test` → all PASS. `cd frontend && npm run build` → clean.

- [ ] **Step 4: Commit**

```bash
git add frontend/src/pages/LoginPage.tsx frontend/src/pages/RegisterPage.tsx
git commit -m "feat(web): restyle login + register to design system

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 11: Cleanup + full verification

**Files:**
- Modify: `frontend/src/App.tsx` (remove `catalog.css` import)
- Delete: `frontend/src/components/catalog.css`; `frontend/src/App.css` (only if confirmed unused via grep)

- [ ] **Step 1: Confirm `catalog.css`/`App.css` are dead**

Run: `cd frontend && grep -rn "catalog.css\|App.css" src` — expect only the `App.tsx` import of `catalog.css` (remove it) and no `App.css` imports (safe to delete). If anything still imports them, restyle that usage first.

- [ ] **Step 2: Remove dead styles**

Remove the `import './components/catalog.css'` line from `App.tsx`; `git rm frontend/src/components/catalog.css`; if `App.css` is unimported, `git rm frontend/src/App.css`.

- [ ] **Step 3: Voice consistency sweep**

Run: `cd frontend && grep -rn "Add to Cart\|Buy Now\|Proceed to checkout" src` — expect NO matches in rendered copy (all replaced per the voice mapping). Fix any stragglers (and their tests).

- [ ] **Step 4: Full verification**

Run: `cd frontend && npm test` → all PASS. `cd frontend && npm run build` → clean (tsc + vite, Tailwind emits one CSS bundle, no `catalog.css` reference).

- [ ] **Step 5: Manual visual smoke (browser)**

With the app running (see repo README + `-Dspring-boot.run.profiles=dev` for seeded data), open each route (`/`, `/shop`, `/collections/:slug`, `/products/:slug`, `/philosophy`, `/cart`, `/checkout`, `/orders`, `/orders/:id`, `/login`, `/register`) and confirm the design system renders (fonts loaded, gold/purple palette, glass nav, footer) and the voice copy is present. Note any gaps.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "chore(web): remove legacy catalog.css/App.css after restyle; voice sweep

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Notes & risks

- **Tailwind v3 vs v4:** we pin v3 to match the Stitch `tailwind.config` format verbatim; do not upgrade to v4 in this phase (its CSS-first config would require rewriting all named tokens).
- **jsdom can't compute Tailwind CSS:** tests assert class presence + text/behaviour, not colors/layout. Visual fidelity is verified by the manual browser smoke (Task 11) against the mockups.
- **Voice ↔ tests:** the top churn risk; every renamed interactive label updates its test in the same task (Global Constraints).
- **Decorative sections:** blog/testimonials/matcher/curator/search/wishlist/chat/newsletter are static/inert — never wired to a backend or shown as real data (§12).
- **Images:** decorative hero/story/philosophy images may use the mockup placeholder URLs or CSS backgrounds; product images always come from real data. Owned assets can replace placeholders later.
- **No backend changes** in this entire phase.
