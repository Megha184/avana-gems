ALTER TABLE products
    ADD COLUMN tax_category VARCHAR(64) NOT NULL DEFAULT 'GEMSTONE_JEWELLERY';

CREATE TABLE addresses (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    name        VARCHAR(120) NOT NULL,
    line1       VARCHAR(200) NOT NULL,
    line2       VARCHAR(200),
    city        VARCHAR(100) NOT NULL,
    state       VARCHAR(100) NOT NULL,
    pincode     VARCHAR(10)  NOT NULL,
    phone       VARCHAR(20)  NOT NULL,
    is_default  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_addresses_user ON addresses(user_id);

CREATE TABLE carts (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT NOT NULL UNIQUE REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
    id         BIGSERIAL PRIMARY KEY,
    cart_id    BIGINT NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    variant_id BIGINT NOT NULL REFERENCES product_variants(id),
    qty        INT NOT NULL CHECK (qty > 0),
    CONSTRAINT uq_cart_variant UNIQUE (cart_id, variant_id)
);
CREATE INDEX idx_cart_items_cart ON cart_items(cart_id);

CREATE TABLE orders (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT NOT NULL REFERENCES users(id),
    status            VARCHAR(32) NOT NULL,
    payment_mode      VARCHAR(16) NOT NULL,
    subtotal          NUMERIC(10,2) NOT NULL,
    gst_amount        NUMERIC(10,2) NOT NULL,
    cod_fee           NUMERIC(10,2) NOT NULL DEFAULT 0,
    prepaid_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    total             NUMERIC(10,2) NOT NULL,
    ship_name         VARCHAR(120) NOT NULL,
    ship_line1        VARCHAR(200) NOT NULL,
    ship_line2        VARCHAR(200),
    ship_city         VARCHAR(100) NOT NULL,
    ship_state        VARCHAR(100) NOT NULL,
    ship_pincode      VARCHAR(10)  NOT NULL,
    ship_phone        VARCHAR(20)  NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_orders_total_nonneg CHECK (total >= 0)
);
CREATE INDEX idx_orders_user ON orders(user_id);

CREATE TABLE order_items (
    id                BIGSERIAL PRIMARY KEY,
    order_id          BIGINT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    variant_id        BIGINT NOT NULL REFERENCES product_variants(id),
    product_name      VARCHAR(200) NOT NULL,
    variant_label     VARCHAR(120) NOT NULL,
    sku               VARCHAR(64)  NOT NULL,
    qty               INT NOT NULL CHECK (qty > 0),
    unit_mrp          NUMERIC(10,2) NOT NULL,
    unit_selling_price NUMERIC(10,2) NOT NULL,
    gst_rate_percent  NUMERIC(5,2) NOT NULL,
    line_total        NUMERIC(10,2) NOT NULL
);
CREATE INDEX idx_order_items_order ON order_items(order_id);
