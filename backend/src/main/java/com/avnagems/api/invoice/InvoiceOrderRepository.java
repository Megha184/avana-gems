package com.avnagems.api.invoice;

import com.avnagems.api.order.Order;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only view over {@link Order} scoped to invoice download (mirrors the
 * review module's ReviewOrderRepository pattern to avoid coupling to the order
 * module's repository).
 *
 * <p>Items are fetch-joined because {@link InvoiceService#renderPdf(Order)}
 * iterates them outside any persistence session.</p>
 */
public interface InvoiceOrderRepository extends Repository<Order, Long> {

    @Query("select distinct o from Order o left join fetch o.items where o.id = :id")
    Optional<Order> findWithItemsById(Long id);
}
