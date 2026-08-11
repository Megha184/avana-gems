package com.avnagems.api.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByUserIdOrderByIdDesc(Long userId);

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    /**
     * Admin order list, optionally filtered by status and/or payment mode
     * (either or both may be null to mean "any").
     */
    @Query("SELECT o FROM Order o "
            + "WHERE (:status IS NULL OR o.status = :status) "
            + "AND (:paymentMode IS NULL OR o.paymentMode = :paymentMode)")
    Page<Order> findForAdmin(@Param("status") OrderStatus status,
                              @Param("paymentMode") PaymentMode paymentMode,
                              Pageable pageable);
}
