package com.coursework.paymentgateway.dto;

import com.coursework.paymentgateway.domain.CallbackMode;
import com.coursework.paymentgateway.domain.PaymentMethod;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
public class PaymentMethodConfigDto {
    private UUID id;
    private String code;
    private String displayName;
    private PaymentMethod paymentMethodType;
    private CallbackMode callbackMode;
    private String supportedBankCode;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
}