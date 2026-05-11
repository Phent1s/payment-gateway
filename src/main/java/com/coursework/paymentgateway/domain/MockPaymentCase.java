package com.coursework.paymentgateway.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MockPaymentCase {

    SUCCESS(
            "Успішна операція",
            null,
            null,
            false
    ),
    INSUFFICIENT_FUNDS(
            "Недостатньо коштів",
            "INSUFFICIENT_FUNDS",
            "Недостатньо коштів на рахунку",
            false
    ),
    CARD_BLOCKED(
            "Картку заблоковано",
            "CARD_BLOCKED",
            "Картку заблоковано банком-емітентом",
            false
    ),
    LIMIT_EXCEEDED(
            "Перевищено ліміт операцій",
            "LIMIT_EXCEEDED",
            "Перевищено ліміт операцій для даної картки",
            false
    ),
    DECLINED_BY_BANK(
            "Відхилено банком",
            "DECLINED_BY_BANK",
            "Транзакцію відхилено банком-емітентом",
            false
    ),
    INVALID_CARD(
            "Невірні дані картки",
            "INVALID_CARD",
            "Надано невірні реквізити картки",
            false
    ),
    PROCESSING_TIMEOUT(
            "Таймаут обробки (демо реконсиляції)",
            null,
            null,
            true
    );

    private final String label;
    private final String errorCode;
    private final String errorMessage;
    private final boolean timeout;
}