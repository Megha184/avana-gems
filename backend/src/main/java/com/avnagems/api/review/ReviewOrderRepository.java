package com.avnagems.api.review;

import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderStatus;
import java.util.Collection;
import org.springframework.data.repository.Repository;

/**
 * Read-only view over {@link Order} scoped to the review module's
 * verified-purchase eligibility check (mirrors the cart module's local
 * VariantRepository pattern to avoid coupling to the order module's repository).
 */
public interface ReviewOrderRepository extends Repository<Order, Long> {

    boolean existsByIdAndUserIdAndStatusIn(Long id, Long userId, Collection<OrderStatus> statuses);
}
