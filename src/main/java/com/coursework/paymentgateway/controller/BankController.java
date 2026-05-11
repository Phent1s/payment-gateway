package com.coursework.paymentgateway.controller;

import com.coursework.paymentgateway.dto.BankDto;
import com.coursework.paymentgateway.service.BankService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/banks")
@RequiredArgsConstructor
public class BankController {

    private final BankService bankService;

    @GetMapping
    public List<BankDto> list() {
        return bankService.listActive();
    }
}