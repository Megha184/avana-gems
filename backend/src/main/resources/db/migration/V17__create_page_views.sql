-- Lightweight first-party page view tracking for admin analytics.
CREATE TABLE page_views (
    id         BIGSERIAL PRIMARY KEY,
    path       VARCHAR(255) NOT NULL,
    visitor_id VARCHAR(64)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_page_views_created_at ON page_views(created_at);
CREATE INDEX idx_page_views_path ON page_views(path);
