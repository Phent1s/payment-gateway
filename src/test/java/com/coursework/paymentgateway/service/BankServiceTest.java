package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.Bank;
import com.coursework.paymentgateway.dto.BankDto;
import com.coursework.paymentgateway.repository.BankRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BankServiceTest {

    @Mock
    private BankRepository bankRepository;

    @InjectMocks
    private BankService bankService;

    @Test
    void listActive_returnsAllActiveBanks() {
        Bank b1 = Bank.builder().code("PRIV").name("PrivatBank").active(true).build();
        Bank b2 = Bank.builder().code("MONO").name("Monobank").active(true).build();
        when(bankRepository.findByActiveTrue()).thenReturn(List.of(b1, b2));

        List<BankDto> result = bankService.listActive();

        assertThat(result).hasSize(2);
        assertThat(result).extracting(BankDto::getCode).containsExactly("PRIV", "MONO");
        assertThat(result).extracting(BankDto::getName).containsExactly("PrivatBank", "Monobank");
    }

    @Test
    void listActive_empty_whenNoBanks() {
        when(bankRepository.findByActiveTrue()).thenReturn(List.of());

        assertThat(bankService.listActive()).isEmpty();
    }
}
