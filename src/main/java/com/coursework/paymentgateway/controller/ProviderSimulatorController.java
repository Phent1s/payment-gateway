package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.dto.DeclineRequest;
import com.coursework.paymentgateway.dto.TransactionResponse;
import com.coursework.paymentgateway.service.ProviderSimulatorService;
import com.coursework.paymentgateway.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/provider")
@RequiredArgsConstructor
public class ProviderSimulatorController {

    private final ProviderSimulatorService providerSimulatorService;
    private final TransactionService transactionService;

    @GetMapping("/transactions")
    public Page<TransactionResponse> listAll(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return transactionService.listAll(status, pageable);
    }

    @PostMapping("/transactions/{id}/approve")
    public ResponseEntity<Void> approve(@PathVariable UUID id) {
        providerSimulatorService.approve(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/transactions/{id}/decline")
    public ResponseEntity<Void> decline(@PathVariable UUID id,
                                        @Valid @RequestBody DeclineRequest body) {
        providerSimulatorService.decline(id, body.getErrorCode());
        return ResponseEntity.ok().build();
    }
}