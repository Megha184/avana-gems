ALTER TABLE orders ADD COLUMN tracking_ref   VARCHAR(120);
ALTER TABLE orders ADD COLUMN courier        VARCHAR(120);
ALTER TABLE orders ADD COLUMN cod_settled_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN cancelled_at   TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN refunded_at    TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN rto_at         TIMESTAMPTZ;
