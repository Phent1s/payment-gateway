--liquibase formatted sql

--changeset coursework:004-transaction-new-columns
ALTER TABLE transactions
    ADD COLUMN payment_method_code VARCHAR(100),
    ADD COLUMN operation_type      VARCHAR(50);