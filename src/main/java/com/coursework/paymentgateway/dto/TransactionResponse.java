package com.coursework.paymentgateway.dto;

import com.coursework.paymentgateway.domain.*;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class TransactionResponse {
    private UUID id;
    private String externalId;
    private String merchantId;
    private TransactionType type;
    private BigDecimal amount;
    private String currency;
    private TransactionStatus status;
    private PaymentMethod paymentMethod;
    private String paymentMethodCode;
    private OperationType operationType;
    private String cardMask;
    private String bankCode;
    private String cardholderName;
    private String providerTransactionId;
    private String errorCode;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}