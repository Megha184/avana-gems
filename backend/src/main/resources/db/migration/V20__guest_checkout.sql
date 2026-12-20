-- Enable true guest checkout: orders no longer require a registered user row.
-- Guest orders store guest_email and a SHA-256 hash of a per-order 256-bit
-- access token (never the raw token).
ALTER TABLE orders ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE orders ADD COLUMN guest_email VARCHAR(255);
ALTER TABLE orders ADD COLUMN guest_token_hash VARCHAR(64);
