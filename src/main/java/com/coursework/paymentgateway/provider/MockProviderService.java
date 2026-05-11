package com.coursework.paymentgateway.provider;

import com.coursework.paymentgateway.domain.MockPaymentCase;
import com.coursework.paymentgateway.domain.TransactionStatus;
import com.coursework.paymentgateway.domain.TransactionType;
import com.coursework.paymentgateway.dto.CallbackRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class MockProviderService {

    private final Map<String, ProviderRequest> pendingAutoRequests   = new ConcurrentHashMap<>();
    private final Map<String, ProviderRequest> pendingManualRequests = new ConcurrentHashMap<>();

    private final RestTemplate restTemplate;
    private final Executor executor;
    private final Random random = new Random();

    @Value("${gateway.mock.success-rate:80}")
    private int successRate;

    @Value("${gateway.mock.min-delay-seconds:2}")
    private int minDelay;

    @Value("${gateway.mock.max-delay-seconds:8}")
    private int maxDelay;

    public MockProviderService(RestTemplate restTemplate,
                               @Qualifier("mockProviderExecutor") Executor executor) {
        this.restTemplate = restTemplate;
        this.executor = executor;
    }

    public String accept(ProviderRequest request) {
        String providerTxId = generateId();
        log.info("[MockProvider] Accepted {} mode={} tx={} providerTx={}",
                request.getType(), request.getCallbackMode(),
                request.getGatewayTransactionId(), providerTxId);

        switch (request.getCallbackMode()) {
            case AUTO -> {
                pendingAutoRequests.put(providerTxId, request);
                CompletableFuture.runAsync(() -> executeAutoCallback(request, providerTxId), executor);
            }
            case MANUAL -> pendingManualRequests.put(providerTxId, request);
            case MOCK_CASE -> {
                MockPaymentCase testCase = request.getTestCase() != null
                        ? request.getTestCase() : MockPaymentCase.SUCCESS;
                if (testCase.isTimeout()) {
                    log.info("[MockProvider] PROCESSING_TIMEOUT case for {}, no callback will be sent", providerTxId);
                } else {
                    CompletableFuture.runAsync(() -> executeMockCaseCallback(request, providerTxId, testCase), executor);
                }
            }
        }
        return providerTxId;
    }

    public void removeManualPending(String providerTxId) {
        pendingManualRequests.remove(providerTxId);
    }

    public Map<String, ProviderRequest> getPendingManualRequests() {
        return Map.copyOf(pendingManualRequests);
    }

    public Map<String, ProviderRequest> getPendingAutoRequests() {
        return Map.copyOf(pendingAutoRequests);
    }


    private void executeAutoCallback(ProviderRequest request, String providerTxId) {
        int delay = minDelay + random.nextInt(Math.max(1, maxDelay - minDelay + 1));
        log.debug("[MockProvider] AUTO {} will resolve in {}s", providerTxId, delay);
        sleepSeconds(delay);

        boolean success = shouldSucceed(request);
        CallbackRequest cb = success
                ? buildSuccess(request, providerTxId)
                : buildDecline(request, providerTxId, randomDeclineCode());

        sendCallback(request.getCallbackUrl(), cb, providerTxId);
        pendingAutoRequests.remove(providerTxId);
    }

    private void executeMockCaseCallback(ProviderRequest request, String providerTxId, MockPaymentCase testCase) {
        sleepSeconds(1);
        CallbackRequest cb;
        if (testCase == MockPaymentCase.SUCCESS) {
            cb = buildSuccess(request, providerTxId);
        } else {
            cb = buildDecline(request, providerTxId, testCase.getErrorCode());
            cb.setErrorMessage(testCase.getErrorMessage());
        }
        sendCallback(request.getCallbackUrl(), cb, providerTxId);
    }

    private void sendCallback(String url, CallbackRequest cb, String providerTxId) {
        log.info("[MockProvider] Sending callback providerTx={} status={} to {}", providerTxId, cb.getStatus(), url);
        try {
            restTemplate.postForEntity(url, cb, Void.class);
        } catch (Exception e) {
            log.error("[MockProvider] Callback failed for {}: {}", providerTxId, e.getMessage());
        }
    }

    private CallbackRequest buildSuccess(ProviderRequest req, String providerTxId) {
        CallbackRequest cb = new CallbackRequest();
        cb.setGatewayTransactionId(req.getGatewayTransactionId());
        cb.setProviderTransactionId(providerTxId);
        cb.setAmount(req.getAmount());
        cb.setCurrency(req.getCurrency());
        cb.setStatus(TransactionStatus.SUCCESS);
        return cb;
    }

    private CallbackRequest buildDecline(ProviderRequest req, String providerTxId, String errorCode) {
        CallbackRequest cb = buildSuccess(req, providerTxId);
        cb.setStatus(TransactionStatus.FAILED);
        cb.setErrorCode(errorCode);
        cb.setErrorMessage(declineMessage(errorCode));
        return cb;
    }

    private boolean shouldSucceed(ProviderRequest request) {
        if (request.getType() == TransactionType.WITHDRAWAL
                && request.getAmount() != null
                && request.getAmount().doubleValue() > 50_000) {
            return random.nextInt(100) < Math.max(successRate - 20, 0);
        }
        return random.nextInt(100) < successRate;
    }

    private String randomDeclineCode() {
        String[] codes = {"INSUFFICIENT_FUNDS", "CARD_BLOCKED", "LIMIT_EXCEEDED", "DECLINED_BY_BANK", "INVALID_CARD"};
        return codes[random.nextInt(codes.length)];
    }

    private static String declineMessage(String code) {
        return switch (code) {
            case "INSUFFICIENT_FUNDS" -> "Недостатньо коштів на рахунку";
            case "CARD_BLOCKED"       -> "Картку заблоковано банком-емітентом";
            case "LIMIT_EXCEEDED"     -> "Перевищено ліміт операцій";
            case "DECLINED_BY_BANK"   -> "Відхилено банком";
            case "INVALID_CARD"       -> "Невірні дані картки";
            default                   -> "Відхилено";
        };
    }

    private static String generateId() {
        return "MOCK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
    }

    private static void sleepSeconds(int seconds) {
        try { TimeUnit.SECONDS.sleep(seconds); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}