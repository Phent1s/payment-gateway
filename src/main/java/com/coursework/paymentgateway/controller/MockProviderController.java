package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.provider.MockProviderService;
import com.coursework.paymentgateway.provider.ProviderRequest;
import com.coursework.paymentgateway.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/mock")
@RequiredArgsConstructor
public class MockProviderController {

    private final MockProviderService mockProviderService;
    private final AuditService auditService;

    @GetMapping("/pending/auto")
    public Map<String, ProviderRequest> getPendingAuto() {
        return mockProviderService.getPendingAutoRequests();
    }

    @GetMapping("/pending/manual")
    public Map<String, ProviderRequest> getPendingManual() {
        return mockProviderService.getPendingManualRequests();
    }

    @GetMapping("/audit/{transactionId}")
    public List<String> getAudit(@PathVariable UUID transactionId) {
        return auditService.getAuditLog(transactionId);
    }
}