package com.avnagems.api.order;

import com.avnagems.api.order.dto.BuyNowRequest;
import com.avnagems.api.order.dto.CheckoutQuoteDto;
import com.avnagems.api.order.dto.OrderCreateResult;
import com.avnagems.api.order.dto.OrderDto;
import com.avnagems.api.order.dto.OrderSummaryDto;
import com.avnagems.api.order.dto.PlaceOrderRequest;
import com.avnagems.api.order.dto.QuoteRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping("/api/checkout/quote")
    public CheckoutQuoteDto quote(Principal principal, @Valid @RequestBody QuoteRequest req) {
        return service.quote(Long.valueOf(principal.getName()), req.paymentMode(), req.couponCode());
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderCreateResult place(Principal principal, @Valid @RequestBody PlaceOrderRequest req) {
        return service.placeOrder(Long.valueOf(principal.getName()), req);
    }

    @PostMapping("/api/orders/buy-now")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderCreateResult buyNow(Principal principal, @Valid @RequestBody BuyNowRequest req) {
        return service.placeBuyNow(Long.valueOf(principal.getName()), req);
    }

    @GetMapping("/api/orders")
    public List<OrderSummaryDto> list(Principal principal) {
        return service.list(Long.valueOf(principal.getName()));
    }

    @GetMapping("/api/orders/{id}")
    public OrderDto get(Principal principal, @PathVariable Long id) {
        return service.get(Long.valueOf(principal.getName()), id);
    }
}
