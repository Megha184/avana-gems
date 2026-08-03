package com.avnagems.api.order;

import com.avnagems.api.common.PageResponse;
import com.avnagems.api.order.dto.AdminOrderDetailDto;
import com.avnagems.api.order.dto.AdminOrderSummaryDto;
import com.avnagems.api.order.dto.AdminRefundRequest;
import com.avnagems.api.order.dto.AdminTransitionRequest;
import com.avnagems.api.order.dto.OrderDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin order management. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher.
 */
@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final OrderService service;

    public AdminOrderController(OrderService service) {
        this.service = service;
    }

    /** Order list, optionally filtered by status and/or payment mode. */
    @GetMapping
    public PageResponse<AdminOrderSummaryDto> list(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentMode paymentMode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "0") int size) {
        return PageResponse.of(service.adminList(status, paymentMode, page, size));
    }

    /** Order detail, including tracking info and the legal next transitions. */
    @GetMapping("/{id}")
    public AdminOrderDetailDto get(@PathVariable Long id) {
        return service.adminGet(id);
    }

    /** Applies a status transition; illegal transitions are rejected 422 by the state machine. */
    @PostMapping("/{id}/transition")
    public OrderDto transition(@PathVariable Long id, @Valid @RequestBody AdminTransitionRequest req) {
        return service.transition(id, req.target(), new TransitionArgs(req.trackingRef(), req.courier()));
    }

    /** Initiates a refund; eligibility and amount rules are enforced by PaymentService. */
    @PostMapping("/{id}/refund")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void refund(@PathVariable Long id, @Valid @RequestBody(required = false) AdminRefundRequest req) {
        AdminRefundRequest body = req == null ? new AdminRefundRequest(null, null) : req;
        service.adminRefund(id, body.amount(), body.reason());
    }
}
