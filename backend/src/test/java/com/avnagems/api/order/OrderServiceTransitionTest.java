package com.avnagems.api.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.avnagems.api.account.AddressService;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.cart.CartService;
import com.avnagems.api.cart.VariantRepository;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
import com.avnagems.api.catalog.ProductVariant;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.coupon.CouponService;
import com.avnagems.api.payment.PaymentRepository;
import com.avnagems.api.payment.PaymentService;
import com.avnagems.api.payment.RazorpayClient;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Unit tests for the admin transition orchestration guards in
 * {@code OrderService.transition} (task 11.1): state-machine legality,
 * system-driven target rejection, SHIPPED tracking-input validation happening
 * strictly BEFORE any write, and the concurrent-loser 422 when the
 * status-guarded UPDATE matches zero rows.
 *
 * <p>Full side-effect coverage (stock restore, refunds, audit timestamps
 * against a real database) belongs to {@code AdminOrderTransitionIT}
 * (task 11.3).</p>
 *
 * Requirements: 9.2, 9.3, 9.10, 9.12
 */
class OrderServiceTransitionTest {

    private OrderRepository orderRepository;
    private JdbcTemplate jdbc;
    private PaymentService paymentService;
    private OrderService service;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        jdbc = mock(JdbcTemplate.class);
        paymentService = mock(PaymentService.class);
        service = new OrderService(
                mock(CartService.class),
                mock(AddressService.class),
                mock(OrderPricingService.class),
                mock(PricingProperties.class),
                mock(VariantRepository.class),
                mock(ProductRepository.class),
                orderRepository,
                mock(EntityManager.class),
                mock(CouponService.class),
                paymentService,
                new OrderStateMachine(),
                mock(PaymentRepository.class),
                mock(RazorpayClient.class),
                jdbc,
                mock(PlatformTransactionManager.class),
                mock(UserRepository.class));
    }

    private Order orderIn(OrderStatus status, PaymentMode mode) {
        Order order = mock(Order.class);
        when(order.getStatus()).thenReturn(status);
        when(order.getPaymentMode()).thenReturn(mode);

        Product product = mock(Product.class);
        when(product.getId()).thenReturn(7L);
        ProductVariant variant = mock(ProductVariant.class);
        when(variant.getId()).thenReturn(11L);
        when(variant.getProduct()).thenReturn(product);
        OrderItem item = mock(OrderItem.class);
        when(item.getVariant()).thenReturn(variant);
        when(item.getQty()).thenReturn(2);
        when(order.getItems()).thenReturn(List.of(item));

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        return order;
    }

    private static void assertApi(Throwable t, HttpStatus status, String code) {
        assertThat(t).isInstanceOf(ApiException.class);
        ApiException api = (ApiException) t;
        assertThat(api.getStatus()).isEqualTo(status);
        assertThat(api.getCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("missing order -> 404 ORDER_NOT_FOUND")
    void missingOrder() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.transition(99L, OrderStatus.FULFILLED, TransitionArgs.NONE))
                .satisfies(t -> assertApi(t, HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND"));
    }

    @Test
    @DisplayName("illegal status pair -> 422 INVALID_STATUS_TRANSITION, no write")
    void illegalPairRejected() {
        orderIn(OrderStatus.DELIVERED, PaymentMode.COD);
        assertThatThrownBy(() -> service.transition(1L, OrderStatus.SHIPPED,
                new TransitionArgs("TRK-1", "BlueDart")))
                .satisfies(t -> assertApi(t, HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_STATUS_TRANSITION"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @DisplayName("system-driven targets (PAID/PAYMENT_FAILED/EXPIRED) -> 422 even when the pair is legal")
    void systemDrivenTargetsRejected() {
        orderIn(OrderStatus.PENDING_PAYMENT, PaymentMode.ONLINE);
        for (OrderStatus target : List.of(
                OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.EXPIRED)) {
            assertThatThrownBy(() -> service.transition(1L, target, TransitionArgs.NONE))
                    .satisfies(t -> assertApi(t, HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_STATUS_TRANSITION"));
        }
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @DisplayName("SHIPPED with blank or missing tracking inputs -> 400 TRACKING_INVALID before any write")
    void shippedRequiresTrackingInputs() {
        orderIn(OrderStatus.FULFILLED, PaymentMode.COD);
        List<TransitionArgs> bad = List.of(
                TransitionArgs.NONE,
                new TransitionArgs("  ", "BlueDart"),
                new TransitionArgs("TRK-1", ""),
                new TransitionArgs("x".repeat(121), "BlueDart"),
                new TransitionArgs("TRK-1", "y".repeat(121)));
        for (TransitionArgs args : bad) {
            assertThatThrownBy(() -> service.transition(1L, OrderStatus.SHIPPED, args))
                    .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "TRACKING_INVALID"));
        }
        // Order status, tracking_ref, and courier untouched (Requirement 9.10).
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @DisplayName("null TransitionArgs treated as missing tracking inputs for SHIPPED")
    void shippedNullArgs() {
        orderIn(OrderStatus.FULFILLED, PaymentMode.COD);
        assertThatThrownBy(() -> service.transition(1L, OrderStatus.SHIPPED, null))
                .satisfies(t -> assertApi(t, HttpStatus.BAD_REQUEST, "TRACKING_INVALID"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @DisplayName("concurrent loser: guarded UPDATE matches zero rows -> 422, no side effects")
    void concurrentLoserGetsInvalidTransition() {
        orderIn(OrderStatus.COD_CONFIRMED, PaymentMode.COD);
        // Mockito's default int stub (0) models the guarded UPDATE losing the race.
        assertThatThrownBy(() -> service.transition(1L, OrderStatus.CANCELLED, TransitionArgs.NONE))
                .satisfies(t -> assertApi(t, HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_STATUS_TRANSITION"));
        // No stock restore, no refund initiation (Requirement 9.12).
        verify(jdbc, never()).update(contains("product_variants"), any(), any());
        verify(paymentService, never()).refund(any(), any(), any());
    }
}
