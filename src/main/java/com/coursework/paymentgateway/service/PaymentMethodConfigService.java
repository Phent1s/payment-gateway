package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.CallbackMode;
import com.coursework.paymentgateway.domain.MockPaymentCase;
import com.coursework.paymentgateway.domain.PaymentMethodConfiguration;
import com.coursework.paymentgateway.dto.MockPaymentCaseDto;
import com.coursework.paymentgateway.dto.PaymentMethodConfigDto;
import com.coursework.paymentgateway.repository.PaymentMethodConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentMethodConfigService {

    private final PaymentMethodConfigRepository repository;

    public List<PaymentMethodConfigDto> listActive() {
        return repository.findByActiveTrue().stream().map(this::toDto).toList();
    }

    public Optional<PaymentMethodConfiguration> findByCode(String code) {
        return repository.findByCodeAndActiveTrue(code);
    }

    public List<MockPaymentCaseDto> listMockCases() {
        return Arrays.stream(MockPaymentCase.values())
                .map(c -> MockPaymentCaseDto.builder()
                        .name(c.name())
                        .label(c.getLabel())
                        .errorCode(c.getErrorCode())
                        .timeout(c.isTimeout())
                        .build())
                .toList();
    }

    public CallbackMode resolveCallbackMode(String code) {
        if (code == null) return CallbackMode.AUTO;
        return findByCode(code).map(PaymentMethodConfiguration::getCallbackMode).orElse(CallbackMode.AUTO);
    }

    private PaymentMethodConfigDto toDto(PaymentMethodConfiguration c) {
        return PaymentMethodConfigDto.builder()
                .id(c.getId())
                .code(c.getCode())
                .displayName(c.getDisplayName())
                .paymentMethodType(c.getPaymentMethodType())
                .callbackMode(c.getCallbackMode())
                .supportedBankCode(c.getSupportedBankCode())
                .minAmount(c.getMinAmount())
                .maxAmount(c.getMaxAmount())
                .build();
    }
}