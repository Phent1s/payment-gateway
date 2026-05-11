package com.coursework.paymentgateway.provider;

import com.coursework.paymentgateway.domain.CallbackMode;
import com.coursework.paymentgateway.domain.MockPaymentCase;
import com.coursework.paymentgateway.domain.PaymentMethod;
import com.coursework.paymentgateway.domain.TransactionType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
public class ProviderRequest {
    private UUID gatewayTransactionId;
    private String externalId;
    private TransactionType type;
    private BigDecimal amount;
    private String currency;
    private PaymentMethod paymentMethod;
    private String cardNumber;
    private String cardExpiry;
    private String cardholderName;
    private String bankCode;
    private String callbackUrl;
    private CallbackMode callbackMode;
    private MockPaymentCase testCase;
}