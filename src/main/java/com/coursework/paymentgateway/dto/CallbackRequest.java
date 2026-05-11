package com.coursework.paymentgateway.dto;

import com.coursework.paymentgateway.domain.TransactionStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;


@Data
public class CallbackRequest {
    private UUID gatewayTransactionId;
    private String providerTransactionId;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String errorCode;
    private String errorMessage;
}