package com.coursework.paymentgateway.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MockPaymentCaseDto {
    private String name;
    private String label;
    private String errorCode;
    private boolean timeout;
}