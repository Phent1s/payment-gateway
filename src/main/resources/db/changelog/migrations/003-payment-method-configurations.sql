--liquibase formatted sql

--changeset coursework:003-create-payment-method-configurations
CREATE TABLE payment_method_configurations
(
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    code                VARCHAR(100)    NOT NULL UNIQUE,
    display_name        VARCHAR(255)    NOT NULL,
    payment_method_type VARCHAR(30)     NOT NULL,
    callback_mode       VARCHAR(20)     NOT NULL DEFAULT 'AUTO',
    supported_bank_code VARCHAR(50),
    min_amount          NUMERIC(19, 4),
    max_amount          NUMERIC(19, 4),
    active              BOOLEAN         NOT NULL DEFAULT TRUE
);

INSERT INTO payment_method_configurations
    (code, display_name, payment_method_type, callback_mode, supported_bank_code, min_amount, max_amount)
VALUES
    ('privatbank_card',    'ПриватБанк — Картка',       'CARD',          'AUTO',      'privatbank', 10,   100000),
    ('monobank_card',      'Monobank — Картка',          'CARD',          'AUTO',      'monobank',   10,   100000),
    ('oschadbank_card',    'Ощадбанк — Картка',          'CARD',          'AUTO',      'oschadbank', 10,    50000),
    ('ukrsibbank_card',    'УкрСибБанк — Картка',        'CARD',          'AUTO',      'ukrsibbank', 10,    50000),
    ('bank_transfer',      'Банківський переказ (IBAN)', 'BANK_TRANSFER', 'AUTO',       NULL,        100,  500000),
    ('manual_test',        'Ручне тестування',           'CARD',          'MANUAL',     NULL,          1, 1000000),
    ('mock_scenario',      'Тестові сценарії (MockCase)','CARD',          'MOCK_CASE',  NULL,          1, 1000000);