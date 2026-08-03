CREATE TABLE content_blocks (
    id          BIGSERIAL PRIMARY KEY,
    block_key   VARCHAR(80) NOT NULL UNIQUE,   -- e.g. 'home.trust_strip'
    type        VARCHAR(16) NOT NULL,          -- TRUST_STRIP|TESTIMONIAL|FAQ|RICH_TEXT
    payload     JSONB NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT content_type_check
        CHECK (type IN ('TRUST_STRIP','TESTIMONIAL','FAQ','RICH_TEXT'))
);
CREATE INDEX idx_content_active_type_sort ON content_blocks(active, type, sort_order);
