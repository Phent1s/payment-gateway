--liquibase formatted sql

--changeset coursework:001-create-transactions
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE transactions
(
    id                      UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    external_id             VARCHAR(255)    NOT NULL,
    merchant_id             VARCHAR(255)    NOT NULL,
    type                    VARCHAR(20)     NOT NULL,
    amount                  NUMERIC(19, 4)  NOT NULL,
    currency                VARCHAR(10)     NOT NULL DEFAULT 'UAH',
    status                  VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    payment_method          VARCHAR(30)     NOT NULL,
    card_mask               VARCHAR(20),
    bank_code               VARCHAR(50),
    cardholder_name         VARCHAR(255),
    provider_transaction_id VARCHAR(255),
    merchant_callback_url   VARCHAR(1000),
    error_code              VARCHAR(50),
    error_message           VARCHAR(500),
    created_at              TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_transactions_external_id   ON transactions (external_id);
CREATE INDEX idx_transactions_merchant_id   ON transactions (merchant_id);
CREATE INDEX idx_transactions_status        ON transactions (status);
CREATE INDEX idx_transactions_created_at    ON transactions (created_at DESC);