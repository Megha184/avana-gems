package com.avnagems.api.cart;

import com.avnagems.api.catalog.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VariantRepository extends JpaRepository<ProductVariant, Long> {

    /**
     * Atomically decrement stock only if enough is available. Returns the number of
     * rows updated (1 on success, 0 when insufficient stock). Bulk JPQL update — it
     * bypasses the persistence context, so callers must flush/clear before reloading
     * affected variants/products.
     */
    @Modifying
    @Query("update ProductVariant v set v.stockQty = v.stockQty - :qty "
            + "where v.id = :id and v.stockQty >= :qty")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);
}
