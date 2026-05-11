package com.coursework.paymentgateway.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class BankDto {
    private String code;
    private String name;
}