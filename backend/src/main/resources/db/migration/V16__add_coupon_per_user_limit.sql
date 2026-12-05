-- Adds optional per-user redemption limit (e.g., 1 = one use per customer) to coupons.
ALTER TABLE coupons ADD COLUMN per_user_limit INT;
