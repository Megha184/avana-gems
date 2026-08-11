package com.avnagems.api.payment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);
    Optional<Payment> findByOrderId(Long orderId);
    Optional<Payment> findByRazorpayPaymentId(String razorpayPaymentId);
    Optional<Payment> findByRazorpayRefundId(String razorpayRefundId);

    /**
     * Payments stuck awaiting refund confirmation — the pending-refund
     * reconciliation poll's candidates (LLD-8): status
     * {@link PaymentStatus#REFUND_PENDING} with a recorded Razorpay refund id.
     */
    List<Payment> findByStatusAndRazorpayRefundIdIsNotNull(PaymentStatus status);
}
