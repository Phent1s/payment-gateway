package com.coursework.paymentgateway.dto;

import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.domain.TransactionType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;


@Data
@Builder
public class MerchantCallbackPayload {
    private UUID transactionId;
    private String externalId;
    private TransactionType type;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String errorCode;
    private String errorMessage;
    private LocalDateTime processedAt;
}