package com.coursework.paymentgateway.repository;

import com.coursework.paymentgateway.domain.Bank;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BankRepository extends JpaRepository<Bank, String> {
    List<Bank> findByActiveTrue();
}