package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.OperationType;
import com.coursework.paymentgateway.domain.TransactionStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final String KEY_PREFIX = "audit:transaction:";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public void logCreated(UUID txId, OperationType opType, String merchantId, String externalId) {
        Map<String, Object> e = entry("CREATED", opType, null, TransactionStatus.PENDING.name());
        e.put("merchant_id", merchantId);
        e.put("external_id", externalId);
        push(txId, e);
    }

    public void logStatusChange(UUID txId, OperationType opType,
                                TransactionStatus from, TransactionStatus to) {
        push(txId, entry("STATUS_CHANGED", opType, from.name(), to.name()));
    }

    public void logCallbackReceived(UUID txId, OperationType opType,
                                    String providerTxId, TransactionStatus status) {
        Map<String, Object> e = entry("CALLBACK_RECEIVED", opType, null, status.name());
        e.put("provider_transaction_id", providerTxId);
        push(txId, e);
    }

    public void logMerchantNotified(UUID txId, String callbackUrl, boolean success) {
        Map<String, Object> e = entry("MERCHANT_NOTIFIED", null, null, null);
        e.put("callback_url", callbackUrl);
        e.put("success", success);
        push(txId, e);
    }

    public void logReconciled(UUID txId, int timeoutMinutes) {
        Map<String, Object> e = entry("RECONCILED", null, TransactionStatus.PROCESSING.name(), TransactionStatus.FAILED.name());
        e.put("reason", "PROCESSING_TIMEOUT");
        e.put("timeout_minutes", timeoutMinutes);
        push(txId, e);
    }

    public List<String> getAuditLog(UUID txId) {
        return redis.opsForList().range(KEY_PREFIX + txId, 0, -1);
    }


    private Map<String, Object> entry(String action, OperationType opType,
                                      String oldStatus, String newStatus) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("action", action);
        if (opType != null) e.put("operation_type", opType.name());
        e.put("old_status", oldStatus);
        e.put("new_status", newStatus);
        e.put("timestamp", LocalDateTime.now().toString());
        return e;
    }

    private void push(UUID txId, Map<String, Object> entry) {
        try {
            String json = objectMapper.writeValueAsString(entry);
            redis.opsForList().rightPush(KEY_PREFIX + txId, json);
            log.debug("Audit [{}]: {}", txId, json);
        } catch (JsonProcessingException ex) {
            log.error("Failed to write audit entry for {}", txId, ex);
        }
    }
}