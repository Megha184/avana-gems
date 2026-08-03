package com.avnagems.api.order;

import com.avnagems.api.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Single source of truth for allowed order status transitions.
 * Encodes exactly the design's transition rules table; every other
 * (from, to) pair is rejected with {@code INVALID_STATUS_TRANSITION} (422).
 */
@Service
public class OrderStateMachine {

    private static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(OrderStatus.PENDING_PAYMENT, EnumSet.of(
                OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.EXPIRED, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.COD_CONFIRMED, EnumSet.of(
                OrderStatus.FULFILLED, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.PAID, EnumSet.of(
                OrderStatus.FULFILLED, OrderStatus.CANCELLED, OrderStatus.REFUNDED));
        ALLOWED.put(OrderStatus.FULFILLED, EnumSet.of(
                OrderStatus.SHIPPED, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.SHIPPED, EnumSet.of(
                OrderStatus.DELIVERED, OrderStatus.RTO_RETURNED));
        ALLOWED.put(OrderStatus.DELIVERED, EnumSet.of(
                OrderStatus.COD_SETTLED, OrderStatus.REFUNDED));
    }

    public boolean canTransition(OrderStatus from, OrderStatus to) {
        Set<OrderStatus> targets = ALLOWED.get(from);
        return targets != null && targets.contains(to);
    }

    public void assertTransition(OrderStatus from, OrderStatus to) {
        if (!canTransition(from, to)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, INVALID_STATUS_TRANSITION,
                    "Cannot transition order from " + from + " to " + to);
        }
    }

    /**
     * Legal target statuses reachable directly from {@code from}, in the
     * stable order declared in {@link #ALLOWED}. Empty for a terminal or
     * unknown status.
     */
    public List<OrderStatus> nextTransitions(OrderStatus from) {
        Set<OrderStatus> targets = ALLOWED.get(from);
        return targets == null ? List.of() : List.copyOf(targets);
    }
}
