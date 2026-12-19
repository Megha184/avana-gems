-- Defer clearing the customer's cart on ONLINE cart-checkout orders until
-- payment is actually confirmed (PAID), so a failed/cancelled attempt never
-- leaves the customer with an empty cart. Buy-now orders always keep FALSE.
ALTER TABLE orders ADD COLUMN clear_cart_on_paid BOOLEAN NOT NULL DEFAULT FALSE;
