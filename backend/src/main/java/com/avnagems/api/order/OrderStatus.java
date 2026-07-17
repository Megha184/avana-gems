package com.avnagems.api.order;

public enum OrderStatus {
    COD_CONFIRMED,
    PENDING_PAYMENT,
    PAID,
    CANCELLED,
    FULFILLED,
    SHIPPED,
    DELIVERED,
    COD_SETTLED,
    REFUNDED
}
