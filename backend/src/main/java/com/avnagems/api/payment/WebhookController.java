package com.avnagems.api.payment;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay webhook entry point: {@code POST /api/payments/webhook}.
 *
 * <p>The body is bound as a raw {@link String} — never a deserialized DTO —
 * so the HMAC in {@link WebhookService} is computed over the exact bytes
 * Razorpay signed, with no re-serialization or charset transformation.</p>
 *
 * <p>Unauthenticated but signature-verified; the {@code permitAll} matcher
 * for this path is added to {@code SecurityConfig} by task 16.1. Responses:
 * 200 only after the processing transaction commits durably (duplicate event
 * ids are a no-op 200); 400 {@code WEBHOOK_SIGNATURE_INVALID} on signature
 * mismatch; any pre-commit failure rolls back and surfaces as 5xx via
 * {@code GlobalExceptionHandler} so Razorpay retries.</p>
 */
@RestController
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/api/payments/webhook")
    public ResponseEntity<Void> webhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        webhookService.handleWebhook(rawBody, signature, eventId);
        return ResponseEntity.ok().build();
    }
}
