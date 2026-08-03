package com.avnagems.api.payment;

import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderStatus;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Read-only view over {@link Order} scoped to the payment module's
 * ownership check and status lookup (mirrors the review module's
 * ReviewOrderRepository pattern to avoid coupling to the order module's
 * repository).
 */
public interface PaymentOrderRepository extends Repository<Order, Long> {

    /** Id + status projection — a JOIN-less, items-free read. */
    interface OrderStatusView {
        Long getId();
        OrderStatus getStatus();
    }

    Optional<OrderStatusView> findByIdAndUserId(Long id, Long userId);
}
