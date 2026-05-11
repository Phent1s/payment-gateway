package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.Transaction;
import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReconciliationService {

    private final TransactionRepository transactionRepository;
    private final AuditService auditService;

    @Value("${gateway.reconciliation.timeout-minutes:10}")
    private int timeoutMinutes;

    @Scheduled(fixedDelayString = "${gateway.reconciliation.check-interval-ms:60000}")
    @Transactional
    public void reconcile() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<Transaction> stuck = transactionRepository
                .findByStatusAndUpdatedAtBefore(TransactionStatus.PROCESSING, threshold);

        if (stuck.isEmpty()) return;

        log.info("[Reconciliation] Found {} stuck PROCESSING transaction(s) older than {} min", stuck.size(), timeoutMinutes);

        for (Transaction tx : stuck) {
            log.warn("[Reconciliation] Closing stuck tx={} method={} age={}min",
                    tx.getId(), tx.getPaymentMethodCode(),
                    java.time.Duration.between(tx.getUpdatedAt(), LocalDateTime.now()).toMinutes());

            tx.setStatus(TransactionStatus.FAILED);
            tx.setErrorCode("RECONCILIATION_TIMEOUT");
            tx.setErrorMessage("Транзакцію закрито автоматично: перевищено ліміт очікування");
            transactionRepository.save(tx);

            auditService.logReconciled(tx.getId(), timeoutMinutes);
        }
    }
}