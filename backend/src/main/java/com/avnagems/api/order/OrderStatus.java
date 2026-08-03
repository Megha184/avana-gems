package com.avnagems.api.order;

public enum OrderStatus {
    COD_CONFIRMED,
    PENDING_PAYMENT,
    PAID,
    PAYMENT_FAILED,
    EXPIRED,
    CANCELLED,
    FULFILLED,
    SHIPPED,
    DELIVERED,
    RTO_RETURNED,
    COD_SETTLED,
    REFUNDED
}
