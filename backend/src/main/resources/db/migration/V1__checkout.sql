CREATE TABLE product (
    id      BIGINT PRIMARY KEY,
    name    TEXT    NOT NULL,
    -- This CHECK does not prevent overselling: a lost update never makes the stock negative.
    stock   INTEGER NOT NULL CHECK (stock >= 0),
    version BIGINT  NOT NULL DEFAULT 0
);

CREATE TABLE reservation (
    id              UUID PRIMARY KEY,
    product_id      BIGINT      NOT NULL REFERENCES product (id),
    idempotency_key TEXT        NOT NULL UNIQUE,
    status          TEXT        NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX reservation_product_status_idx ON reservation (product_id, status);

INSERT INTO product (id, name, stock) VALUES (1, 'Limited sneaker', 100);
