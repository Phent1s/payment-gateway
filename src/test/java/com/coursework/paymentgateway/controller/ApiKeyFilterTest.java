package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiKeyFilterTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StubController())
                .addFilters(new SecurityConfig.ApiKeyFilter("secret-key"))
                .build();
    }

    @Test
    void missingApiKey_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/deposits"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongApiKey_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/deposits")
                        .header("X-Api-Key", "wrong-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void correctApiKey_passesThrough() throws Exception {
        mockMvc.perform(post("/api/v1/deposits")
                        .header("X-Api-Key", "secret-key"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPath_banks_passesWithoutApiKey() throws Exception {
        mockMvc.perform(get("/api/v1/banks"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPath_callback_passesWithoutApiKey() throws Exception {
        mockMvc.perform(post("/api/v1/callback"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPath_paymentMethods_passesWithoutApiKey() throws Exception {
        mockMvc.perform(get("/api/v1/payment-methods"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPath_staticJs_passesWithoutApiKey() throws Exception {
        mockMvc.perform(get("/js/app.js"))
                .andExpect(status().isOk());
    }

    @Test
    void protectedPath_transactions_returns401WithoutKey() throws Exception {
        mockMvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isUnauthorized());
    }

    /** Minimal stub controller so standaloneSetup has something to dispatch to. */
    @RestController
    static class StubController {
        @PostMapping({"/api/v1/deposits", "/api/v1/callback"})
        String post() { return "ok"; }

        @GetMapping({"/api/v1/banks", "/api/v1/payment-methods", "/api/v1/transactions", "/js/app.js"})
        String get() { return "ok"; }
    }
}
