package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.CallbackMode;
import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.dto.CallbackRequest;
import com.coursework.paymentgateway.provider.MockProviderService;
import com.coursework.paymentgateway.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProviderSimulatorService {

    private static final java.util.Map<String, String> DECLINE_MESSAGES = java.util.Map.of(
            "INSUFFICIENT_FUNDS", "Недостатньо коштів на рахунку",
            "CARD_BLOCKED",       "Картку заблоковано банком-емітентом",
            "LIMIT_EXCEEDED",     "Перевищено ліміт операцій",
            "DECLINED_BY_BANK",   "Відхилено банком",
            "INVALID_CARD",       "Невірні дані картки"
    );

    private final TransactionRepository transactionRepository;
    private final TransactionService transactionService;
    private final MockProviderService mockProviderService;
    private final PaymentMethodConfigService paymentMethodConfigService;

    public void approve(UUID transactionId) {
        var tx = findManualTransaction(transactionId);
        var cb = buildCallback(tx.getId(), tx.getProviderTransactionId(), tx.getAmount(), tx.getCurrency());
        cb.setStatus(TransactionStatus.SUCCESS);
        transactionService.processCallback(cb);
        mockProviderService.removeManualPending(tx.getProviderTransactionId());
    }

    public void decline(UUID transactionId, String errorCode) {
        var tx = findManualTransaction(transactionId);
        var cb = buildCallback(tx.getId(), tx.getProviderTransactionId(), tx.getAmount(), tx.getCurrency());
        cb.setStatus(TransactionStatus.FAILED);
        cb.setErrorCode(errorCode);
        cb.setErrorMessage(DECLINE_MESSAGES.getOrDefault(errorCode, "Відхилено"));
        transactionService.processCallback(cb);
        mockProviderService.removeManualPending(tx.getProviderTransactionId());
    }


    private com.coursework.paymentgateway.domain.Transaction findManualTransaction(UUID id) {
        var tx = transactionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + id));

        if (tx.getStatus() != TransactionStatus.PROCESSING) {
            throw new IllegalArgumentException("Transaction " + id + " is not in PROCESSING state");
        }
        var mode = paymentMethodConfigService.resolveCallbackMode(tx.getPaymentMethodCode());
        if (mode != CallbackMode.MANUAL) {
            throw new IllegalArgumentException("Transaction " + id + " is not a MANUAL transaction");
        }
        return tx;
    }

    private CallbackRequest buildCallback(UUID txId, String providerTxId,
                                          java.math.BigDecimal amount, String currency) {
        var cb = new CallbackRequest();
        cb.setGatewayTransactionId(txId);
        cb.setProviderTransactionId(providerTxId);
        cb.setAmount(amount);
        cb.setCurrency(currency);
        return cb;
    }
}