CREATE TABLE collections (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    slug            VARCHAR(160) NOT NULL UNIQUE,
    collection_type VARCHAR(20)  NOT NULL,
    sort_order      INT          NOT NULL DEFAULT 0,
    active          BOOLEAN      NOT NULL DEFAULT true,
    CONSTRAINT collections_type_check
        CHECK (collection_type IN ('STONE', 'PURPOSE', 'ZODIAC', 'CURATED'))
);

CREATE TABLE products (
    id                   BIGSERIAL PRIMARY KEY,
    name                 VARCHAR(200)  NOT NULL,
    slug                 VARCHAR(200)  NOT NULL UNIQUE,
    description          TEXT,
    certification_label  VARCHAR(120),
    selling_fast         BOOLEAN       NOT NULL DEFAULT false,
    active               BOOLEAN       NOT NULL DEFAULT true,
    -- denormalized review fields (populated in Phase 5; defaulted now so sorts work)
    avg_rating           NUMERIC(2,1)  NOT NULL DEFAULT 0.0,
    review_count         INT           NOT NULL DEFAULT 0,
    -- denormalized read fields, recomputed on every admin write
    min_price            NUMERIC(10,2) NOT NULL DEFAULT 0,
    max_discount_percent INT           NOT NULL DEFAULT 0,
    total_stock          INT           NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE product_variants (
    id            BIGSERIAL PRIMARY KEY,
    product_id    BIGINT        NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    label         VARCHAR(120)  NOT NULL,
    mrp           NUMERIC(10,2) NOT NULL,
    selling_price NUMERIC(10,2) NOT NULL,
    stock_qty     INT           NOT NULL DEFAULT 0,
    sku           VARCHAR(80)   NOT NULL UNIQUE,
    CONSTRAINT variant_price_check CHECK (selling_price <= mrp AND selling_price >= 0)
);

CREATE TABLE product_images (
    id         BIGSERIAL PRIMARY KEY,
    product_id BIGINT       NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    url        VARCHAR(500) NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0
);

CREATE TABLE product_collections (
    product_id    BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    collection_id BIGINT NOT NULL REFERENCES collections(id) ON DELETE CASCADE,
    PRIMARY KEY (product_id, collection_id)
);

CREATE INDEX idx_products_active_minprice ON products (active, min_price);
CREATE INDEX idx_variants_product ON product_variants (product_id);
CREATE INDEX idx_images_product ON product_images (product_id);
CREATE INDEX idx_prodcoll_collection ON product_collections (collection_id);
