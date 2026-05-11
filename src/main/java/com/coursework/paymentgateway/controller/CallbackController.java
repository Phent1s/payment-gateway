package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.dto.CallbackRequest;
import com.coursework.paymentgateway.service.TransactionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CallbackController {

    private final TransactionService transactionService;


    @PostMapping("/callback")
    public ResponseEntity<Void> handleCallback(@RequestBody CallbackRequest callback) {
        log.info("Callback received: gatewayTxId={} providerTxId={} status={}",
                callback.getGatewayTransactionId(),
                callback.getProviderTransactionId(),
                callback.getStatus());
        transactionService.processCallback(callback);
        return ResponseEntity.ok().build();
    }
}