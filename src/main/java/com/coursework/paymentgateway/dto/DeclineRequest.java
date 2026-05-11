package com.coursework.paymentgateway.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DeclineRequest {
    @NotBlank(message = "errorCode is required")
    private String errorCode;
}