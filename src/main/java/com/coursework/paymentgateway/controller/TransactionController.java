package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.domain.TransactionType;
import com.coursework.paymentgateway.dto.DepositRequest;
import com.coursework.paymentgateway.dto.TransactionResponse;
import com.coursework.paymentgateway.dto.WithdrawalRequest;
import com.coursework.paymentgateway.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("/deposits")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public TransactionResponse deposit(@Valid @RequestBody DepositRequest request) {
        return transactionService.deposit(request);
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public TransactionResponse withdrawal(@Valid @RequestBody WithdrawalRequest request) {
        return transactionService.withdrawal(request);
    }

    @GetMapping("/transactions/{id}")
    public TransactionResponse getById(@PathVariable UUID id) {
        return transactionService.getById(id);
    }

    @GetMapping("/transactions")
    public Page<TransactionResponse> list(
            @RequestParam String merchantId,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return transactionService.list(merchantId, status, type, pageable);
    }
}