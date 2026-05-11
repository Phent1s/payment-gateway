package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.dto.BankDto;
import com.coursework.paymentgateway.repository.BankRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BankService {

    private final BankRepository bankRepository;

    public List<BankDto> listActive() {
        return bankRepository.findByActiveTrue().stream()
                .map(b -> BankDto.builder().code(b.getCode()).name(b.getName()).build())
                .toList();
    }
}