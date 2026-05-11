package com.coursework.paymentgateway.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "payment_method_configurations")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentMethodConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String code;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method_type", nullable = false, length = 30)
    private PaymentMethod paymentMethodType;

    @Enumerated(EnumType.STRING)
    @Column(name = "callback_mode", nullable = false, length = 20)
    private CallbackMode callbackMode;

    @Column(name = "supported_bank_code", length = 50)
    private String supportedBankCode;

    @Column(name = "min_amount", precision = 19, scale = 4)
    private BigDecimal minAmount;

    @Column(name = "max_amount", precision = 19, scale = 4)
    private BigDecimal maxAmount;

    @Column(nullable = false)
    private boolean active;
}