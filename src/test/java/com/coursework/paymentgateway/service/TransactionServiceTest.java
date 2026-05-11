package com.coursework.paymentgateway.service;

import com.coursework.paymentgateway.domain.*;
import com.coursework.paymentgateway.dto.*;
import com.coursework.paymentgateway.provider.MockProviderService;
import com.coursework.paymentgateway.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock private TransactionRepository transactionRepository;
    @Mock private MockProviderService mockProviderService;
    @Mock private PaymentMethodConfigService paymentMethodConfigService;
    @Mock private AuditService auditService;
    @Mock private RestTemplate restTemplate;
    @Mock private Executor merchantCallbackExecutor;

    @InjectMocks
    private TransactionService transactionService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(transactionService, "callbackBaseUrl", "http://localhost:8080");
    }

    // --- deposit ---

    @Test
    void deposit_createsTransactionWithProcessingStatus() {
        UUID txId = UUID.randomUUID();
        stubSaveWithId(txId);
        when(transactionRepository.existsByExternalIdAndMerchantId("ext-1", "merchant-1")).thenReturn(false);
        when(paymentMethodConfigService.resolveCallbackMode(null)).thenReturn(CallbackMode.AUTO);
        when(mockProviderService.accept(any())).thenReturn("MOCK-123");

        TransactionResponse result = transactionService.deposit(depositRequest("ext-1", "merchant-1"));

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.PROCESSING);
        assertThat(result.getType()).isEqualTo(TransactionType.DEPOSIT);
        assertThat(result.getExternalId()).isEqualTo("ext-1");
        assertThat(result.getProviderTransactionId()).isEqualTo("MOCK-123");
        assertThat(result.getCardMask()).isEqualTo("**** **** **** 9999");
        verify(transactionRepository, times(2)).save(any());
    }

    @Test
    void deposit_resolvesPaymentMethodFromCode() {
        UUID txId = UUID.randomUUID();
        stubSaveWithId(txId);
        when(transactionRepository.existsByExternalIdAndMerchantId(any(), any())).thenReturn(false);
        when(paymentMethodConfigService.resolveCallbackMode("privatbank_card")).thenReturn(CallbackMode.MANUAL);
        PaymentMethodConfiguration cfg = PaymentMethodConfiguration.builder()
                .code("privatbank_card").paymentMethodType(PaymentMethod.BANK_TRANSFER)
                .callbackMode(CallbackMode.MANUAL).active(true).build();
        when(paymentMethodConfigService.findByCode("privatbank_card")).thenReturn(Optional.of(cfg));

        DepositRequest req = depositRequest("ext-3", "merchant-1");
        req.setPaymentMethodCode("privatbank_card");

        TransactionResponse result = transactionService.deposit(req);

        assertThat(result.getPaymentMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
    }

    @Test
    void deposit_duplicateExternalId_throwsException() {
        when(transactionRepository.existsByExternalIdAndMerchantId("ext-dup", "merchant-1")).thenReturn(true);

        assertThatThrownBy(() -> transactionService.deposit(depositRequest("ext-dup", "merchant-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ext-dup")
                .hasMessageContaining("merchant-1");

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deposit_masksShortCardNumber() {
        stubSaveWithId(UUID.randomUUID());
        when(transactionRepository.existsByExternalIdAndMerchantId(any(), any())).thenReturn(false);
        when(paymentMethodConfigService.resolveCallbackMode(null)).thenReturn(CallbackMode.AUTO);

        DepositRequest req = depositRequest("ext-5", "merchant-1");
        req.setCardNumber("1234");

        TransactionResponse result = transactionService.deposit(req);

        assertThat(result.getCardMask()).isEqualTo("**** **** **** 1234");
    }

    // --- withdrawal ---

    @Test
    void withdrawal_createsTransactionWithProcessingStatus() {
        UUID txId = UUID.randomUUID();
        stubSaveWithId(txId);
        when(transactionRepository.existsByExternalIdAndMerchantId("ext-2", "merchant-1")).thenReturn(false);
        when(paymentMethodConfigService.resolveCallbackMode(null)).thenReturn(CallbackMode.AUTO);

        TransactionResponse result = transactionService.withdrawal(withdrawalRequest("ext-2", "merchant-1"));

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.PROCESSING);
        assertThat(result.getType()).isEqualTo(TransactionType.WITHDRAWAL);
        assertThat(result.getMerchantId()).isEqualTo("merchant-1");
    }

    @Test
    void withdrawal_duplicateExternalId_throwsException() {
        when(transactionRepository.existsByExternalIdAndMerchantId("ext-dup", "merchant-2")).thenReturn(true);

        assertThatThrownBy(() -> transactionService.withdrawal(withdrawalRequest("ext-dup", "merchant-2")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ext-dup");
    }

    // --- processCallback ---

    @Test
    void processCallback_success_updatesStatusAndProviderTxId() {
        UUID txId = UUID.randomUUID();
        Transaction tx = processingTx(txId, TransactionType.DEPOSIT);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any())).thenReturn(tx);

        transactionService.processCallback(callback(txId, TransactionStatus.SUCCESS, null));

        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.SUCCESS);
        assertThat(tx.getProviderTransactionId()).isEqualTo("MOCK-PROV-1");
        verify(transactionRepository).save(tx);
    }

    @Test
    void processCallback_failed_setsErrorCode() {
        UUID txId = UUID.randomUUID();
        Transaction tx = processingTx(txId, TransactionType.WITHDRAWAL);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any())).thenReturn(tx);

        CallbackRequest cb = callback(txId, TransactionStatus.FAILED, "INSUFFICIENT_FUNDS");
        cb.setErrorMessage("Недостатньо коштів");
        transactionService.processCallback(cb);

        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.FAILED);
        assertThat(tx.getErrorCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(tx.getErrorMessage()).isEqualTo("Недостатньо коштів");
    }

    @Test
    void processCallback_ignoresWhenAlreadyResolved() {
        UUID txId = UUID.randomUUID();
        Transaction tx = processingTx(txId, TransactionType.DEPOSIT);
        tx.setStatus(TransactionStatus.SUCCESS);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));

        transactionService.processCallback(callback(txId, TransactionStatus.SUCCESS, null));

        verify(transactionRepository, never()).save(any());
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.SUCCESS);
    }

    @Test
    void processCallback_transactionNotFound_throwsException() {
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findById(txId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.processCallback(callback(txId, TransactionStatus.SUCCESS, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(txId.toString());
    }

    @Test
    void processCallback_setsDepositCallbackOperationType() {
        UUID txId = UUID.randomUUID();
        Transaction tx = processingTx(txId, TransactionType.DEPOSIT);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any())).thenReturn(tx);

        transactionService.processCallback(callback(txId, TransactionStatus.SUCCESS, null));

        assertThat(tx.getOperationType()).isEqualTo(OperationType.DEPOSIT_CALLBACK);
    }

    @Test
    void processCallback_setsWithdrawalCallbackOperationType() {
        UUID txId = UUID.randomUUID();
        Transaction tx = processingTx(txId, TransactionType.WITHDRAWAL);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any())).thenReturn(tx);

        transactionService.processCallback(callback(txId, TransactionStatus.SUCCESS, null));

        assertThat(tx.getOperationType()).isEqualTo(OperationType.WITHDRAWAL_CALLBACK);
    }

    // --- getById ---

    @Test
    void getById_found_returnsResponse() {
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(processingTx(txId, TransactionType.DEPOSIT)));

        TransactionResponse result = transactionService.getById(txId);

        assertThat(result.getId()).isEqualTo(txId);
        assertThat(result.getStatus()).isEqualTo(TransactionStatus.PROCESSING);
    }

    @Test
    void getById_notFound_throwsException() {
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findById(txId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.getById(txId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(txId.toString());
    }

    // --- list ---

    @Test
    void list_noFilters_delegatesToFindByMerchantId() {
        PageRequest pageable = PageRequest.of(0, 20);
        Page<Transaction> page = new PageImpl<>(List.of(processingTx(UUID.randomUUID(), TransactionType.DEPOSIT)));
        when(transactionRepository.findByMerchantId("merchant-1", pageable)).thenReturn(page);

        Page<TransactionResponse> result = transactionService.list("merchant-1", null, null, pageable);

        assertThat(result.getContent()).hasSize(1);
        verify(transactionRepository).findByMerchantId("merchant-1", pageable);
    }

    @Test
    void list_withStatusFilter_delegatesToCorrectQuery() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(transactionRepository.findByMerchantIdAndStatus("m1", TransactionStatus.PROCESSING, pageable))
                .thenReturn(Page.empty(pageable));

        transactionService.list("m1", TransactionStatus.PROCESSING, null, pageable);

        verify(transactionRepository).findByMerchantIdAndStatus("m1", TransactionStatus.PROCESSING, pageable);
    }

    @Test
    void list_withTypeFilter_delegatesToCorrectQuery() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(transactionRepository.findByMerchantIdAndType("m1", TransactionType.DEPOSIT, pageable))
                .thenReturn(Page.empty(pageable));

        transactionService.list("m1", null, TransactionType.DEPOSIT, pageable);

        verify(transactionRepository).findByMerchantIdAndType("m1", TransactionType.DEPOSIT, pageable);
    }

    @Test
    void list_withBothFilters_delegatesToCorrectQuery() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(transactionRepository.findByMerchantIdAndStatusAndType(
                "m1", TransactionStatus.SUCCESS, TransactionType.WITHDRAWAL, pageable))
                .thenReturn(Page.empty(pageable));

        transactionService.list("m1", TransactionStatus.SUCCESS, TransactionType.WITHDRAWAL, pageable);

        verify(transactionRepository).findByMerchantIdAndStatusAndType(
                "m1", TransactionStatus.SUCCESS, TransactionType.WITHDRAWAL, pageable);
    }

    // --- helpers ---

    private void stubSaveWithId(UUID id) {
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction t = inv.getArgument(0);
            if (t.getId() == null) t.setId(id);
            return t;
        });
    }

    private DepositRequest depositRequest(String externalId, String merchantId) {
        DepositRequest req = new DepositRequest();
        req.setExternalId(externalId);
        req.setMerchantId(merchantId);
        req.setAmount(BigDecimal.valueOf(100));
        req.setCurrency("UAH");
        req.setCardNumber("4111111111119999");
        return req;
    }

    private WithdrawalRequest withdrawalRequest(String externalId, String merchantId) {
        WithdrawalRequest req = new WithdrawalRequest();
        req.setExternalId(externalId);
        req.setMerchantId(merchantId);
        req.setAmount(BigDecimal.valueOf(50));
        req.setCurrency("UAH");
        req.setCardNumber("4111111111119999");
        return req;
    }

    private Transaction processingTx(UUID id, TransactionType type) {
        return Transaction.builder()
                .id(id)
                .externalId("ext-1")
                .merchantId("merchant-1")
                .type(type)
                .operationType(type == TransactionType.DEPOSIT
                        ? OperationType.DEPOSIT_INIT : OperationType.WITHDRAWAL_INIT)
                .amount(BigDecimal.valueOf(100))
                .currency("UAH")
                .status(TransactionStatus.PROCESSING)
                .paymentMethod(PaymentMethod.CARD)
                .build();
    }

    private CallbackRequest callback(UUID txId, TransactionStatus status, String errorCode) {
        CallbackRequest cb = new CallbackRequest();
        cb.setGatewayTransactionId(txId);
        cb.setProviderTransactionId("MOCK-PROV-1");
        cb.setStatus(status);
        cb.setAmount(BigDecimal.valueOf(100));
        cb.setCurrency("UAH");
        cb.setErrorCode(errorCode);
        return cb;
    }
}
