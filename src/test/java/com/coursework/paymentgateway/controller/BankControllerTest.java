package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.dto.BankDto;
import com.coursework.paymentgateway.service.BankService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BankController.class)
@AutoConfigureMockMvc(addFilters = false)
class BankControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BankService bankService;

    @Test
    void listBanks_returnsActiveBanks() throws Exception {
        when(bankService.listActive()).thenReturn(List.of(
                BankDto.builder().code("PRIV").name("PrivatBank").build(),
                BankDto.builder().code("MONO").name("Monobank").build()
        ));

        mockMvc.perform(get("/api/v1/banks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].code").value("PRIV"))
                .andExpect(jsonPath("$[0].name").value("PrivatBank"))
                .andExpect(jsonPath("$[1].code").value("MONO"));
    }

    @Test
    void listBanks_emptyList() throws Exception {
        when(bankService.listActive()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/banks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }
}
