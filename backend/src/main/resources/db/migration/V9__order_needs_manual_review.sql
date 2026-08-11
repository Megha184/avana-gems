ALTER TABLE orders ADD COLUMN needs_manual_review        BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE orders ADD COLUMN needs_manual_review_reason TEXT;
