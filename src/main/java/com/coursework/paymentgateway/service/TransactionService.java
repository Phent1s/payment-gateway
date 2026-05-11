package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.*;
import com.coursework.paymentgateway.dto.*;
import com.coursework.paymentgateway.provider.MockProviderService;
import com.coursework.paymentgateway.provider.ProviderRequest;
import com.coursework.paymentgateway.repository.TransactionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final MockProviderService mockProviderService;
    private final PaymentMethodConfigService paymentMethodConfigService;
    private final AuditService auditService;
    private final RestTemplate restTemplate;
    private final Executor merchantCallbackExecutor;

    @Value("${gateway.callback-base-url}")
    private String callbackBaseUrl;

    public TransactionService(TransactionRepository transactionRepository,
                              MockProviderService mockProviderService,
                              PaymentMethodConfigService paymentMethodConfigService,
                              AuditService auditService,
                              RestTemplate restTemplate,
                              @Qualifier("merchantCallbackExecutor") Executor merchantCallbackExecutor) {
        this.transactionRepository = transactionRepository;
        this.mockProviderService = mockProviderService;
        this.paymentMethodConfigService = paymentMethodConfigService;
        this.auditService = auditService;
        this.restTemplate = restTemplate;
        this.merchantCallbackExecutor = merchantCallbackExecutor;
    }

    @Transactional
    public TransactionResponse deposit(DepositRequest req) {
        ensureNoDuplicate(req.getExternalId(), req.getMerchantId());

        PaymentMethod method = resolvePaymentMethod(req.getPaymentMethodCode(), req.getPaymentMethod());
        CallbackMode callbackMode = paymentMethodConfigService.resolveCallbackMode(req.getPaymentMethodCode());

        Transaction tx = Transaction.builder()
                .externalId(req.getExternalId())
                .merchantId(req.getMerchantId())
                .type(TransactionType.DEPOSIT)
                .operationType(OperationType.DEPOSIT_INIT)
                .amount(req.getAmount())
                .currency(req.getCurrency())
                .status(TransactionStatus.PENDING)
                .paymentMethod(method)
                .paymentMethodCode(req.getPaymentMethodCode())
                .cardMask(maskCard(req.getCardNumber()))
                .cardholderName(req.getCardholderName())
                .bankCode(req.getBankCode())
                .merchantCallbackUrl(req.getMerchantCallbackUrl())
                .build();

        tx = transactionRepository.save(tx);
        auditService.logCreated(tx.getId(), OperationType.DEPOSIT_INIT, tx.getMerchantId(), tx.getExternalId());

        sendToProvider(tx, callbackMode, req.getCardNumber(), req.getCardExpiry(), req.getTestCase());
        return toResponse(tx);
    }

    @Transactional
    public TransactionResponse withdrawal(WithdrawalRequest req) {
        ensureNoDuplicate(req.getExternalId(), req.getMerchantId());

        PaymentMethod method = resolvePaymentMethod(req.getPaymentMethodCode(), req.getPaymentMethod());
        CallbackMode callbackMode = paymentMethodConfigService.resolveCallbackMode(req.getPaymentMethodCode());

        Transaction tx = Transaction.builder()
                .externalId(req.getExternalId())
                .merchantId(req.getMerchantId())
                .type(TransactionType.WITHDRAWAL)
                .operationType(OperationType.WITHDRAWAL_INIT)
                .amount(req.getAmount())
                .currency(req.getCurrency())
                .status(TransactionStatus.PENDING)
                .paymentMethod(method)
                .paymentMethodCode(req.getPaymentMethodCode())
                .cardMask(maskCard(req.getCardNumber()))
                .cardholderName(req.getCardholderName())
                .bankCode(req.getBankCode())
                .merchantCallbackUrl(req.getMerchantCallbackUrl())
                .build();

        tx = transactionRepository.save(tx);
        auditService.logCreated(tx.getId(), OperationType.WITHDRAWAL_INIT, tx.getMerchantId(), tx.getExternalId());

        sendToProvider(tx, callbackMode, req.getCardNumber(), null, req.getTestCase());
        return toResponse(tx);
    }

    @Transactional
    public void processCallback(CallbackRequest callback) {
        Transaction tx = transactionRepository.findById(callback.getGatewayTransactionId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Transaction not found: " + callback.getGatewayTransactionId()));

        if (tx.getStatus() != TransactionStatus.PROCESSING) {
            log.warn("Ignoring callback for tx={} — status={} is not PROCESSING", tx.getId(), tx.getStatus());
            return;
        }

        OperationType cbOpType = tx.getType() == TransactionType.DEPOSIT
                ? OperationType.DEPOSIT_CALLBACK : OperationType.WITHDRAWAL_CALLBACK;

        TransactionStatus prev = tx.getStatus();
        tx.setStatus(callback.getStatus());
        tx.setOperationType(cbOpType);
        tx.setProviderTransactionId(callback.getProviderTransactionId());
        tx.setErrorCode(callback.getErrorCode());
        tx.setErrorMessage(callback.getErrorMessage());
        transactionRepository.save(tx);

        auditService.logCallbackReceived(tx.getId(), cbOpType,
                callback.getProviderTransactionId(), callback.getStatus());
        auditService.logStatusChange(tx.getId(), cbOpType, prev, callback.getStatus());

        log.info("Transaction {} {} -> {}", tx.getId(), prev, callback.getStatus());

        if (tx.getMerchantCallbackUrl() != null) {
            Transaction finalTx = tx;
            CompletableFuture.runAsync(() -> notifyMerchant(finalTx), merchantCallbackExecutor);
        }
    }

    public TransactionResponse getById(UUID id) {
        return toResponse(transactionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + id)));
    }

    public Page<TransactionResponse> list(String merchantId, TransactionStatus status,
                                          TransactionType type, Pageable pageable) {
        Page<Transaction> page;
        if (status != null && type != null) {
            page = transactionRepository.findByMerchantIdAndStatusAndType(merchantId, status, type, pageable);
        } else if (status != null) {
            page = transactionRepository.findByMerchantIdAndStatus(merchantId, status, pageable);
        } else if (type != null) {
            page = transactionRepository.findByMerchantIdAndType(merchantId, type, pageable);
        } else {
            page = transactionRepository.findByMerchantId(merchantId, pageable);
        }
        return page.map(this::toResponse);
    }

    public Page<TransactionResponse> listAll(TransactionStatus status, Pageable pageable) {
        Page<Transaction> page = status != null
                ? transactionRepository.findByStatus(status, pageable)
                : transactionRepository.findAll(pageable);
        return page.map(this::toResponse);
    }


    private void sendToProvider(Transaction tx, CallbackMode callbackMode,
                                String cardNumber, String cardExpiry, MockPaymentCase testCase) {
        ProviderRequest req = ProviderRequest.builder()
                .gatewayTransactionId(tx.getId())
                .externalId(tx.getExternalId())
                .type(tx.getType())
                .amount(tx.getAmount())
                .currency(tx.getCurrency())
                .paymentMethod(tx.getPaymentMethod())
                .cardNumber(cardNumber)
                .cardExpiry(cardExpiry)
                .cardholderName(tx.getCardholderName())
                .bankCode(tx.getBankCode())
                .callbackUrl(callbackBaseUrl + "/api/v1/callback")
                .callbackMode(callbackMode)
                .testCase(testCase)
                .build();

        String providerTxId = mockProviderService.accept(req);

        tx.setProviderTransactionId(providerTxId);
        tx.setStatus(TransactionStatus.PROCESSING);
        transactionRepository.save(tx);

        OperationType initType = tx.getType() == TransactionType.DEPOSIT
                ? OperationType.DEPOSIT_INIT : OperationType.WITHDRAWAL_INIT;
        auditService.logStatusChange(tx.getId(), initType, TransactionStatus.PENDING, TransactionStatus.PROCESSING);
    }

    private void notifyMerchant(Transaction tx) {
        MerchantCallbackPayload payload = MerchantCallbackPayload.builder()
                .transactionId(tx.getId())
                .externalId(tx.getExternalId())
                .type(tx.getType())
                .status(tx.getStatus())
                .amount(tx.getAmount())
                .currency(tx.getCurrency())
                .errorCode(tx.getErrorCode())
                .errorMessage(tx.getErrorMessage())
                .processedAt(LocalDateTime.now())
                .build();
        boolean success = false;
        try {
            ResponseEntity<Void> resp = restTemplate.postForEntity(tx.getMerchantCallbackUrl(), payload, Void.class);
            success = resp.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            log.warn("Failed to notify merchant for tx={}: {}", tx.getId(), e.getMessage());
        }
        auditService.logMerchantNotified(tx.getId(), tx.getMerchantCallbackUrl(), success);
    }

    private PaymentMethod resolvePaymentMethod(String code, PaymentMethod fallback) {
        if (code != null) {
            return paymentMethodConfigService.findByCode(code)
                    .map(c -> c.getPaymentMethodType())
                    .orElse(fallback != null ? fallback : PaymentMethod.CARD);
        }
        return fallback != null ? fallback : PaymentMethod.CARD;
    }

    private void ensureNoDuplicate(String externalId, String merchantId) {
        if (transactionRepository.existsByExternalIdAndMerchantId(externalId, merchantId)) {
            throw new IllegalArgumentException(
                    "Duplicate external_id '" + externalId + "' for merchant '" + merchantId + "'");
        }
    }

    private String maskCard(String card) {
        if (card == null || card.length() < 4) return card;
        return "**** **** **** " + card.substring(card.length() - 4);
    }

    private TransactionResponse toResponse(Transaction tx) {
        return TransactionResponse.builder()
                .id(tx.getId()).externalId(tx.getExternalId()).merchantId(tx.getMerchantId())
                .type(tx.getType()).operationType(tx.getOperationType())
                .amount(tx.getAmount()).currency(tx.getCurrency()).status(tx.getStatus())
                .paymentMethod(tx.getPaymentMethod()).paymentMethodCode(tx.getPaymentMethodCode())
                .cardMask(tx.getCardMask()).bankCode(tx.getBankCode()).cardholderName(tx.getCardholderName())
                .providerTransactionId(tx.getProviderTransactionId())
                .errorCode(tx.getErrorCode()).errorMessage(tx.getErrorMessage())
                .createdAt(tx.getCreatedAt()).updatedAt(tx.getUpdatedAt())
                .build();
    }
}