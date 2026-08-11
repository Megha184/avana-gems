CREATE TABLE reviews (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT NOT NULL REFERENCES users(id),
    product_id   BIGINT NOT NULL REFERENCES products(id),
    order_id     BIGINT NOT NULL REFERENCES orders(id),
    rating       SMALLINT NOT NULL,
    title        VARCHAR(160),
    body         TEXT,
    status       VARCHAR(10) NOT NULL DEFAULT 'PENDING',  -- PENDING|APPROVED|REJECTED
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    moderated_at TIMESTAMPTZ,
    CONSTRAINT reviews_rating_check CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT reviews_status_check CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    CONSTRAINT uq_review_user_product_order UNIQUE (user_id, product_id, order_id)
);
CREATE INDEX idx_reviews_product_status ON reviews(product_id, status);
