package com.coursework.paymentgateway.dto;

import com.coursework.paymentgateway.domain.MockPaymentCase;
import com.coursework.paymentgateway.domain.PaymentMethod;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class WithdrawalRequest {

    @NotBlank(message = "merchant_id is required")
    private String merchantId;

    @NotBlank(message = "external_id is required")
    private String externalId;

    @NotNull(message = "amount is required")
    @DecimalMin(value = "0.01", message = "amount must be > 0")
    @Digits(integer = 15, fraction = 4)
    private BigDecimal amount;

    @NotBlank(message = "currency is required")
    private String currency = "UAH";

    private String paymentMethodCode;

    private PaymentMethod paymentMethod;

    private String cardNumber;
    private String cardExpiry;
    private String cardCvv;
    private String cardholderName;

    private String bankCode;
    private String iban;

    private MockPaymentCase testCase;

    private String merchantCallbackUrl;
}