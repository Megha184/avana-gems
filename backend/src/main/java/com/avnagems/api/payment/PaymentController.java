package com.avnagems.api.payment;

import com.avnagems.api.payment.dto.VerifyRequest;
import com.avnagems.api.payment.dto.VerifyResult;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer-facing payment endpoints. The webhook endpoint lives with the
 * webhook handler (task 7.1), not here.
 */
@RestController
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /**
     * Verifies the Razorpay browser-callback signature for the authenticated
     * customer's own order and returns 200 with the order's current status.
     * Verification is provisional — it never confirms the order by itself.
     */
    @PostMapping("/api/payments/verify")
    public VerifyResult verify(Principal principal, @Valid @RequestBody VerifyRequest req) {
        return service.verify(Long.valueOf(principal.getName()), req);
    }
}
