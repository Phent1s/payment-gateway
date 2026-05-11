--liquibase formatted sql

--changeset coursework:002-create-banks
CREATE TABLE banks
(
    code   VARCHAR(50)  PRIMARY KEY,
    name   VARCHAR(255) NOT NULL,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO banks (code, name) VALUES
    ('privatbank',  'ПриватБанк'),
    ('monobank',    'Монобанк'),
    ('oschadbank',  'Ощадбанк'),
    ('ukrsibbank',  'УкрСибБанк'),
    ('raiffeisen',  'Райффайзен Банк'),
    ('pumb',        'ПУМБ');