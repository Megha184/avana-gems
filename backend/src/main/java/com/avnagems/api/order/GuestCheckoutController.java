package com.avnagems.api.order;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.invoice.InvoiceService;
import com.avnagems.api.order.dto.CheckoutQuoteDto;
import com.avnagems.api.order.dto.GuestCheckoutDtos;
import com.avnagems.api.order.dto.OrderDto;
import com.avnagems.api.payment.PaymentService;
import com.avnagems.api.payment.dto.PaymentInitResponse;
import com.avnagems.api.payment.dto.VerifyResult;
import jakarta.validation.Valid;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public guest checkout endpoints. Prices and stock are always computed server-side;
 * post-placement access to an order, payment init, payment verification, or invoice
 * requires the order's 256-bit guest token (verified constant-time against its SHA-256 hash).
 */
@RestController
@RequestMapping("/api/guest")
public class GuestCheckoutController {

    private static final Set<OrderStatus> CONFIRMED_STATUSES = EnumSet.of(
            OrderStatus.PAID,
            OrderStatus.COD_CONFIRMED,
            OrderStatus.FULFILLED,
            OrderStatus.SHIPPED,
            OrderStatus.DELIVERED,
            OrderStatus.COD_SETTLED,
            OrderStatus.REFUNDED);

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final InvoiceService invoiceService;

    public GuestCheckoutController(
            OrderService orderService,
            PaymentService paymentService,
            InvoiceService invoiceService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.invoiceService = invoiceService;
    }

    @PostMapping("/checkout/quote")
    public CheckoutQuoteDto quote(@Valid @RequestBody GuestCheckoutDtos.QuoteRequest req) {
        return orderService.quoteGuest(req);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public GuestCheckoutDtos.OrderCreateResult place(@Valid @RequestBody GuestCheckoutDtos.PlaceOrderRequest req) {
        return orderService.placeGuestOrder(req);
    }

    @GetMapping("/orders/{id}")
    public OrderDto getOrder(@PathVariable Long id, @RequestParam("token") String token) {
        return orderService.getGuestOrder(id, token);
    }

    @GetMapping("/orders/{id}/payment-init")
    public PaymentInitResponse getPaymentInit(@PathVariable Long id, @RequestParam("token") String token) {
        return paymentService.getGuestPaymentInit(id, token);
    }

    @PostMapping("/payments/verify")
    public VerifyResult verifyPayment(@Valid @RequestBody GuestCheckoutDtos.VerifyPaymentRequest req) {
        return paymentService.verifyGuest(req);
    }

    @GetMapping(value = "/orders/{id}/invoice", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoice(
            @PathVariable Long id, @RequestParam("token") String token) {
        Order order = orderService.loadGuestOrderEntity(id, token);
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
}
