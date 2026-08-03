package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Thin Spring {@link RestClient} wrapper over the Razorpay Orders, Refunds,
 * and status-fetch REST APIs — the only class that talks to Razorpay.
 *
 * <p>Authentication is HTTP Basic with the key id as username and the key
 * secret as password ({@link RazorpayProperties}); the secret never leaves
 * this class.</p>
 *
 * <p><b>Creation calls</b> ({@code createOrder}, {@code createRefund}) retry
 * with exponential backoff: 3 attempts, initial delay 1s, doubling (1s, 2s).
 * Exhausted order-creation retries surface {@code PAYMENT_INIT_FAILED}
 * (HTTP 502); exhausted refund-creation retries surface
 * {@code REFUND_INIT_FAILED} (HTTP 502).</p>
 *
 * <p><b>Status-fetch calls</b> ({@code fetchPaymentsForOrder},
 * {@code fetchRefund}) never retry within a cycle: a failed fetch propagates
 * as-is so the reconciliation job logs it and retries on the next scan
 * cycle, leaving every order and payment record unchanged.</p>
 */
@Service
public class RestRazorpayClient implements RazorpayClient {

    private static final Logger log = LoggerFactory.getLogger(RestRazorpayClient.class);

    static final String BASE_URL = "https://api.razorpay.com/v1";
    private static final int MAX_ATTEMPTS = 3;
    private static final long INITIAL_BACKOFF_MS = 1_000;

    private final RestClient restClient;

    public RestRazorpayClient(RestClient.Builder builder, RazorpayProperties props) {
        String basicAuth = Base64.getEncoder().encodeToString(
                (props.getKeyId() + ":" + props.getKeySecret()).getBytes(StandardCharsets.UTF_8));
        this.restClient = builder
                .baseUrl(BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basicAuth)
                .build();
    }

    @Override
    public RazorpayOrder createOrder(long amountPaise, String receipt, String currency) {
        Map<String, Object> body = Map.of(
                "amount", amountPaise,
                "currency", currency,
                "receipt", receipt);
        return withRetry("order creation",
                () -> restClient.post()
                        .uri("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(RazorpayOrder.class),
                "PAYMENT_INIT_FAILED",
                "Payment initialization failed; please retry payment.");
    }

    @Override
    public RazorpayRefund createRefund(String razorpayPaymentId, Long amountPaise) {
        Map<String, Object> body = new HashMap<>();
        if (amountPaise != null) {
            body.put("amount", amountPaise); // omitted amount = full refund
        }
        return withRetry("refund creation",
                () -> restClient.post()
                        .uri("/payments/{paymentId}/refund", razorpayPaymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(RazorpayRefund.class),
                "REFUND_INIT_FAILED",
                "Refund initiation failed; please retry.");
    }

    @Override
    public List<RazorpayPayment> fetchPaymentsForOrder(String razorpayOrderId) {
        // Status-fetch: NO retry within a cycle — failures propagate so the
        // reconciliation job logs and retries on the next scan cycle.
        PaymentCollection collection = restClient.get()
                .uri("/orders/{orderId}/payments", razorpayOrderId)
                .retrieve()
                .body(PaymentCollection.class);
        return collection == null || collection.items() == null ? List.of() : collection.items();
    }

    @Override
    public RazorpayRefund fetchRefund(String razorpayRefundId) {
        // Status-fetch: NO retry within a cycle — failures propagate so the
        // reconciliation job logs and retries on the next scan cycle.
        return restClient.get()
                .uri("/refunds/{refundId}", razorpayRefundId)
                .retrieve()
                .body(RazorpayRefund.class);
    }

    /**
     * Runs a creation call with up to {@value #MAX_ATTEMPTS} attempts and
     * exponential backoff (1s initial delay, doubling). Exhausted retries —
     * or an interrupt while backing off — surface an {@link ApiException}
     * with the given code and HTTP 502.
     */
    private <T> T withRetry(String operation, Supplier<T> call, String errorCode, String errorMessage) {
        long backoffMs = INITIAL_BACKOFF_MS;
        RestClientException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return call.get();
            } catch (RestClientException e) {
                lastFailure = e;
                log.warn("Razorpay {} attempt {}/{} failed: {}", operation, attempt, MAX_ATTEMPTS, e.getMessage());
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(backoffMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new ApiException(HttpStatus.BAD_GATEWAY, errorCode, errorMessage);
                    }
                    backoffMs *= 2;
                }
            }
        }
        log.error("Razorpay {} failed after {} attempts", operation, MAX_ATTEMPTS, lastFailure);
        throw new ApiException(HttpStatus.BAD_GATEWAY, errorCode, errorMessage);
    }

    /** Wrapper for Razorpay collection responses: {@code {entity, count, items}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaymentCollection(List<RazorpayPayment> items) {
    }
}
