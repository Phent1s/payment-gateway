package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.domain.*;
import com.coursework.paymentgateway.dto.*;
import com.coursework.paymentgateway.service.TransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransactionController.class)
@AutoConfigureMockMvc(addFilters = false)
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private TransactionService transactionService;

    // --- POST /deposits ---

    @Test
    void deposit_validRequest_returns202() throws Exception {
        when(transactionService.deposit(any())).thenReturn(response(TransactionType.DEPOSIT));

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(depositRequest())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.cardMask").value("**** **** **** 9999"))
                .andExpect(jsonPath("$.merchantId").value("merchant-1"));
    }

    @Test
    void deposit_missingMerchantId_returns400WithFieldDetail() throws Exception {
        DepositRequest req = depositRequest();
        req.setMerchantId(null);

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.details.merchantId").exists());
    }

    @Test
    void deposit_missingExternalId_returns400() throws Exception {
        DepositRequest req = depositRequest();
        req.setExternalId(null);

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.externalId").exists());
    }

    @Test
    void deposit_zeroAmount_returns400() throws Exception {
        DepositRequest req = depositRequest();
        req.setAmount(BigDecimal.ZERO);

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.amount").exists());
    }

    @Test
    void deposit_nullAmount_returns400() throws Exception {
        DepositRequest req = depositRequest();
        req.setAmount(null);

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.amount").exists());
    }

    @Test
    void deposit_duplicateExternalId_returns400() throws Exception {
        when(transactionService.deposit(any()))
                .thenThrow(new IllegalArgumentException("Duplicate external_id 'ext-1' for merchant 'merchant-1'"));

        mockMvc.perform(post("/api/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(depositRequest())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Duplicate external_id 'ext-1' for merchant 'merchant-1'"));
    }

    // --- POST /withdrawals ---

    @Test
    void withdrawal_validRequest_returns202() throws Exception {
        when(transactionService.withdrawal(any())).thenReturn(response(TransactionType.WITHDRAWAL));

        mockMvc.perform(post("/api/v1/withdrawals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withdrawalRequest())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
    }

    @Test
    void withdrawal_missingMerchantId_returns400() throws Exception {
        WithdrawalRequest req = withdrawalRequest();
        req.setMerchantId(null);

        mockMvc.perform(post("/api/v1/withdrawals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.merchantId").exists());
    }

    @Test
    void withdrawal_missingExternalId_returns400() throws Exception {
        WithdrawalRequest req = withdrawalRequest();
        req.setExternalId(null);

        mockMvc.perform(post("/api/v1/withdrawals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.externalId").exists());
    }

    // --- GET /transactions/{id} ---

    @Test
    void getTransaction_found_returns200() throws Exception {
        UUID txId = UUID.randomUUID();
        TransactionResponse resp = response(TransactionType.DEPOSIT);
        resp.setId(txId);
        when(transactionService.getById(txId)).thenReturn(resp);

        mockMvc.perform(get("/api/v1/transactions/{id}", txId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txId.toString()))
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
    }

    @Test
    void getTransaction_notFound_returns400() throws Exception {
        UUID txId = UUID.randomUUID();
        when(transactionService.getById(txId))
                .thenThrow(new IllegalArgumentException("Transaction not found: " + txId));

        mockMvc.perform(get("/api/v1/transactions/{id}", txId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Transaction not found: " + txId));
    }

    // --- GET /transactions ---

    @Test
    void listTransactions_returns200WithPage() throws Exception {
        when(transactionService.list(eq("merchant-1"), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(response(TransactionType.DEPOSIT))));

        mockMvc.perform(get("/api/v1/transactions").param("merchantId", "merchant-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].type").value("DEPOSIT"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void listTransactions_withStatusFilter_returns200() throws Exception {
        when(transactionService.list(eq("merchant-1"), eq(TransactionStatus.SUCCESS), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/transactions")
                        .param("merchantId", "merchant-1")
                        .param("status", "SUCCESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void listTransactions_withTypeFilter_returns200() throws Exception {
        when(transactionService.list(eq("merchant-1"), any(), eq(TransactionType.WITHDRAWAL), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(response(TransactionType.WITHDRAWAL))));

        mockMvc.perform(get("/api/v1/transactions")
                        .param("merchantId", "merchant-1")
                        .param("type", "WITHDRAWAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("WITHDRAWAL"));
    }

    // --- helpers ---

    private DepositRequest depositRequest() {
        DepositRequest req = new DepositRequest();
        req.setMerchantId("merchant-1");
        req.setExternalId("ext-1");
        req.setAmount(BigDecimal.valueOf(100));
        req.setCurrency("UAH");
        req.setCardNumber("4111111111119999");
        return req;
    }

    private WithdrawalRequest withdrawalRequest() {
        WithdrawalRequest req = new WithdrawalRequest();
        req.setMerchantId("merchant-1");
        req.setExternalId("ext-2");
        req.setAmount(BigDecimal.valueOf(50));
        req.setCurrency("UAH");
        req.setCardNumber("4111111111119999");
        return req;
    }

    private TransactionResponse response(TransactionType type) {
        return TransactionResponse.builder()
                .id(UUID.randomUUID())
                .externalId("ext-1")
                .merchantId("merchant-1")
                .type(type)
                .operationType(type == TransactionType.DEPOSIT
                        ? OperationType.DEPOSIT_INIT : OperationType.WITHDRAWAL_INIT)
                .amount(BigDecimal.valueOf(100))
                .currency("UAH")
                .status(TransactionStatus.PROCESSING)
                .paymentMethod(PaymentMethod.CARD)
                .cardMask("**** **** **** 9999")
                .build();
    }
}
