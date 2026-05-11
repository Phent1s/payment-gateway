package com.coursework.paymentgateway.repository;

import com.coursework.paymentgateway.domain.Transaction;
import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.domain.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByExternalIdAndMerchantId(String externalId, String merchantId);

    boolean existsByExternalIdAndMerchantId(String externalId, String merchantId);

    Page<Transaction> findByMerchantId(String merchantId, Pageable pageable);
    Page<Transaction> findByMerchantIdAndStatus(String merchantId, TransactionStatus status, Pageable pageable);
    Page<Transaction> findByMerchantIdAndType(String merchantId, TransactionType type, Pageable pageable);
    Page<Transaction> findByMerchantIdAndStatusAndType(String merchantId, TransactionStatus status,
                                                       TransactionType type, Pageable pageable);

    Page<Transaction> findByStatus(TransactionStatus status, Pageable pageable);

    List<Transaction> findByStatusAndUpdatedAtBefore(TransactionStatus status, LocalDateTime before);
}