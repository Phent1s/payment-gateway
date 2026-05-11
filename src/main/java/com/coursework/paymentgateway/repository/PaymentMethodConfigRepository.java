package com.coursework.paymentgateway.repository;

import com.coursework.paymentgateway.domain.PaymentMethodConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentMethodConfigRepository extends JpaRepository<PaymentMethodConfiguration, UUID> {
    List<PaymentMethodConfiguration> findByActiveTrue();
    Optional<PaymentMethodConfiguration> findByCodeAndActiveTrue(String code);
}