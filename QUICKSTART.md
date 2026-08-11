# Avana Gems — Quick Start (see the website in ~2 minutes)

This runs the whole site on your Mac with **no payment keys and no secrets** — just
a database, the backend, and the website. You'll be able to sign in and click all
the way through to placing an order.

## What you need (one-time)
- **Java 21** (you already have it — it's what the backend is built with)
- **Node 22+** (for the website)
- **Docker Desktop** (only used to run the database) — or Colima, whichever you use

## Run it — 3 terminals

**1) Start the database**
```bash
cd avna-gems
docker compose up -d          # starts PostgreSQL on port 5432
```

**2) Start the backend (the "data" side)**
```bash
cd avna-gems/backend
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```
The `dev` profile fills in safe local defaults for you, seeds demo products and a
demo login, and lets Cash-on-Delivery checkout work **without any Razorpay keys**.
Wait until it prints that it started on port 8080.

**3) Start the website**
```bash
cd avna-gems/frontend
npm install      # first time only
npm run dev      # opens on http://localhost:5173
```

Now open **http://localhost:5173** in your browser.

## Your demo login
The sign-in page is pre-filled with these, so you can just click **Sign In**:

| Role | Email (username) | Password |
|---|---|---|
| Customer | `demo@avanagems.com` | `avana123` |
| Admin | `admin@avanagems.com` | `admin123` |

## What you can do
1. Land on the home page ("the face") — hero, collections, featured product.
2. Click **Explore Collections** → the Shop page with all products, filters and sorting.
3. Open any product → see the price, discount, and choose **Add to Ritual** (add to cart)
   or **Set Your Intention** (buy now).
4. Open the cart → change the **quantity**, see the **price** update.
5. **Proceed to checkout** → your saved address is already there → keep **Cash on Delivery**
   → **Place order (COD)**.
6. See the order confirmation, then **Orders** in the top bar for your order history.

## Swapping in your own product photos
See `frontend/public/products/README.md` — just drop your JPGs in that folder using
the listed file names.

## Notes
- Only the **Online payment (Razorpay)** option needs real test keys; **Cash on Delivery
  works out of the box**, which is all you need to see the full flow.
- To reset the demo data, stop the backend, run `docker compose down -v`, then start again.
