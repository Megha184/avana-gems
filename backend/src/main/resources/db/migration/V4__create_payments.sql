CREATE TABLE payments (
    id                  BIGSERIAL PRIMARY KEY,
    order_id            BIGINT NOT NULL REFERENCES orders(id),
    razorpay_order_id   VARCHAR(64)  NOT NULL UNIQUE,
    razorpay_payment_id VARCHAR(64)  UNIQUE,
    amount              NUMERIC(10,2) NOT NULL,      -- rupees; paise derived on send
    currency            VARCHAR(3)   NOT NULL DEFAULT 'INR',
    status              VARCHAR(32)  NOT NULL,        -- CREATED|SIGNATURE_VERIFIED|CAPTURED|FAILED|REFUND_PENDING|REFUNDED
    method              VARCHAR(32),                  -- upi|card|netbanking (from Razorpay)
    razorpay_refund_id  VARCHAR(64)  UNIQUE,
    refund_amount       NUMERIC(10,2),
    raw_payload         JSONB,                        -- last webhook/verify payload
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_order ON payments(order_id);

CREATE TABLE processed_webhook_events (
    event_id     VARCHAR(80) PRIMARY KEY,   -- Razorpay x-razorpay-event-id (or payload id)
    event_type   VARCHAR(64) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE orders ADD COLUMN paid_at           TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN stock_decremented BOOLEAN NOT NULL DEFAULT FALSE;
