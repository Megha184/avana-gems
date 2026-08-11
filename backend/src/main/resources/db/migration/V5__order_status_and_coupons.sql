CREATE TABLE coupons (
    id           BIGSERIAL PRIMARY KEY,
    code         VARCHAR(40)  NOT NULL UNIQUE,   -- stored/compared uppercase
    type         VARCHAR(10)  NOT NULL,          -- PERCENT | FLAT
    value        NUMERIC(10,2) NOT NULL,         -- percent (0-100) or flat rupees
    min_order    NUMERIC(10,2) NOT NULL DEFAULT 0,
    valid_from   TIMESTAMPTZ,
    valid_to     TIMESTAMPTZ,
    usage_limit  INT,                            -- null = unlimited
    used_count   INT NOT NULL DEFAULT 0,
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT coupons_type_check  CHECK (type IN ('PERCENT','FLAT')),
    CONSTRAINT coupons_value_check CHECK (value >= 0),
    CONSTRAINT coupons_pct_range   CHECK (type <> 'PERCENT' OR value <= 100)
);
CREATE INDEX idx_coupons_active_code ON coupons(active, code);

ALTER TABLE orders ADD COLUMN coupon_id       BIGINT REFERENCES coupons(id);
ALTER TABLE orders ADD COLUMN coupon_code     VARCHAR(40);
ALTER TABLE orders ADD COLUMN coupon_discount NUMERIC(10,2) NOT NULL DEFAULT 0;
