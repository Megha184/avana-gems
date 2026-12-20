package com.avnagems.api.invoice;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderStatus;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Invoice download with ownership authorization (Requirements 6.3–6.7).
 *
 * <p>Authorization decision matrix:</p>
 * <ul>
 *   <li>Confirmed_Order owned by the requester → 200 PDF (Requirement 6.3)</li>
 *   <li>Any Confirmed_Order when the requester holds ADMIN → 200 PDF (Requirement 6.7)</li>
 *   <li>Owned (or admin-visible) but not a Confirmed_Order → 409
 *       {@code INVOICE_NOT_AVAILABLE} (Requirement 6.4)</li>
 *   <li>Missing, or owned by another user for a non-admin requester → 404
 *       {@code ORDER_NOT_FOUND}; cross-user access returns 404, not 403, so
 *       existence is never disclosed (Requirement 6.5)</li>
 *   <li>Unauthenticated → 401 via the security layer's
 *       {@code anyRequest().authenticated()} rule, before this controller runs
 *       (Requirement 6.6)</li>
 * </ul>
 */
@RestController
public class InvoiceController {

    /**
     * Confirmed_Order statuses: PAID or COD_CONFIRMED, or any status reachable
     * from those (see requirements glossary).
     */
    private static final Set<OrderStatus> CONFIRMED_STATUSES = EnumSet.of(
            OrderStatus.PAID,
            OrderStatus.COD_CONFIRMED,
            OrderStatus.FULFILLED,
            OrderStatus.SHIPPED,
            OrderStatus.DELIVERED,
            OrderStatus.COD_SETTLED,
            OrderStatus.REFUNDED);

    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    private final InvoiceService invoiceService;
    private final InvoiceOrderRepository orderRepository;

    public InvoiceController(InvoiceService invoiceService, InvoiceOrderRepository orderRepository) {
        this.invoiceService = invoiceService;
        this.orderRepository = orderRepository;
    }

    @GetMapping(value = "/api/orders/{id}/invoice", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> download(Authentication authentication, @PathVariable Long id) {
        // Not-found and other-user's-order collapse into the same 404 so a
        // non-admin cannot probe whether an order id exists (Requirement 6.5).
        Order order = orderRepository.findWithItemsById(id)
                .filter(o -> isAdmin(authentication)
                        || (o.getUserId() != null && o.getUserId().equals(requesterId(authentication))))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));

        if (!CONFIRMED_STATUSES.contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_AVAILABLE",
                    "Invoice is available once the order is confirmed");
        }

        byte[] pdf = invoiceService.renderPdf(order);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"invoice-" + order.getId() + ".pdf\"")
                .body(pdf);
    }

    /** JwtAuthFilter sets the principal name to the numeric user id. */
    private static Long requesterId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }

    private static boolean isAdmin(Authentication authentication) {
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (ROLE_ADMIN.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
