package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.CallbackMode;
import com.coursework.paymentgateway.domain.MockPaymentCase;
import com.coursework.paymentgateway.domain.PaymentMethod;
import com.coursework.paymentgateway.domain.PaymentMethodConfiguration;
import com.coursework.paymentgateway.dto.MockPaymentCaseDto;
import com.coursework.paymentgateway.dto.PaymentMethodConfigDto;
import com.coursework.paymentgateway.repository.PaymentMethodConfigRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentMethodConfigServiceTest {

    @Mock
    private PaymentMethodConfigRepository repository;

    @InjectMocks
    private PaymentMethodConfigService service;

    @Test
    void listActive_returnsMappedDtos() {
        when(repository.findByActiveTrue()).thenReturn(List.of(config("privatbank_card", CallbackMode.AUTO)));

        List<PaymentMethodConfigDto> result = service.listActive();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCode()).isEqualTo("privatbank_card");
        assertThat(result.get(0).getCallbackMode()).isEqualTo(CallbackMode.AUTO);
        assertThat(result.get(0).getPaymentMethodType()).isEqualTo(PaymentMethod.CARD);
    }

    @Test
    void findByCode_found() {
        PaymentMethodConfiguration cfg = config("mono_card", CallbackMode.MANUAL);
        when(repository.findByCodeAndActiveTrue("mono_card")).thenReturn(Optional.of(cfg));

        Optional<PaymentMethodConfiguration> result = service.findByCode("mono_card");

        assertThat(result).isPresent();
        assertThat(result.get().getCode()).isEqualTo("mono_card");
        assertThat(result.get().getCallbackMode()).isEqualTo(CallbackMode.MANUAL);
    }

    @Test
    void findByCode_notFound() {
        when(repository.findByCodeAndActiveTrue("unknown")).thenReturn(Optional.empty());

        assertThat(service.findByCode("unknown")).isEmpty();
    }

    @Test
    void resolveCallbackMode_withValidCode_returnsConfiguredMode() {
        when(repository.findByCodeAndActiveTrue("mock_card"))
                .thenReturn(Optional.of(config("mock_card", CallbackMode.MOCK_CASE)));

        assertThat(service.resolveCallbackMode("mock_card")).isEqualTo(CallbackMode.MOCK_CASE);
    }

    @Test
    void resolveCallbackMode_nullCode_defaultsToAuto() {
        assertThat(service.resolveCallbackMode(null)).isEqualTo(CallbackMode.AUTO);
    }

    @Test
    void resolveCallbackMode_unknownCode_defaultsToAuto() {
        when(repository.findByCodeAndActiveTrue("unknown")).thenReturn(Optional.empty());

        assertThat(service.resolveCallbackMode("unknown")).isEqualTo(CallbackMode.AUTO);
    }

    @Test
    void listMockCases_containsAllEnumValues() {
        List<MockPaymentCaseDto> result = service.listMockCases();

        String[] expectedNames = Arrays.stream(MockPaymentCase.values())
                .map(Enum::name).toArray(String[]::new);
        assertThat(result).hasSize(MockPaymentCase.values().length);
        assertThat(result).extracting(MockPaymentCaseDto::getName)
                .containsExactlyInAnyOrder(expectedNames);
    }

    @Test
    void listMockCases_timeoutCaseFlaggedCorrectly() {
        List<MockPaymentCaseDto> result = service.listMockCases();

        MockPaymentCaseDto timeoutDto = result.stream()
                .filter(d -> d.getName().equals(MockPaymentCase.PROCESSING_TIMEOUT.name()))
                .findFirst().orElseThrow();
        assertThat(timeoutDto.isTimeout()).isTrue();

        MockPaymentCaseDto successDto = result.stream()
                .filter(d -> d.getName().equals(MockPaymentCase.SUCCESS.name()))
                .findFirst().orElseThrow();
        assertThat(successDto.isTimeout()).isFalse();
    }

    private PaymentMethodConfiguration config(String code, CallbackMode mode) {
        return PaymentMethodConfiguration.builder()
                .id(UUID.randomUUID())
                .code(code)
                .displayName("Display " + code)
                .paymentMethodType(PaymentMethod.CARD)
                .callbackMode(mode)
                .active(true)
                .minAmount(BigDecimal.ONE)
                .maxAmount(BigDecimal.valueOf(100_000))
                .build();
    }
}
