package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.dto.MockPaymentCaseDto;
import com.coursework.paymentgateway.dto.PaymentMethodConfigDto;
import com.coursework.paymentgateway.service.PaymentMethodConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payment-methods")
@RequiredArgsConstructor
public class PaymentMethodController {

    private final PaymentMethodConfigService configService;

    @GetMapping
    public List<PaymentMethodConfigDto> list() {
        return configService.listActive();
    }

    @GetMapping("/mock-cases")
    public List<MockPaymentCaseDto> mockCases() {
        return configService.listMockCases();
    }
}