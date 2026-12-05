CREATE TABLE blog_posts (
    id               BIGSERIAL PRIMARY KEY,
    slug             VARCHAR(160) NOT NULL UNIQUE,
    title            VARCHAR(200) NOT NULL,
    category         VARCHAR(60) NOT NULL,
    excerpt          VARCHAR(300) NOT NULL,
    body             TEXT NOT NULL,
    cover_image_url  VARCHAR(300),
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    published_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_blog_active_published ON blog_posts(active, published_at DESC);
