package com.avnagems.api.review;

import com.avnagems.api.order.OrderItem;
import com.avnagems.api.order.OrderStatus;
import com.avnagems.api.review.dto.ReviewableItemDto;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only view over {@link OrderItem} scoped to the review module:
 * the verified-purchase eligibility check (does the order contain a variant
 * of the reviewed product?) and the reviewable-items listing.
 */
public interface ReviewOrderItemRepository extends Repository<OrderItem, Long> {

    boolean existsByOrderIdAndVariantProductId(Long orderId, Long productId);

    /**
     * Order items from the user's orders in the given statuses for which the
     * user has not yet written a review of the item's product against that
     * order, newest orders first.
     */
    @Query("""
            select new com.avnagems.api.review.dto.ReviewableItemDto(
                    o.id, p.id, p.slug, i.productName, i.variantLabel, i.sku, o.createdAt)
            from OrderItem i
                join i.order o
                join i.variant v
                join v.product p
            where o.userId = :userId
                and o.status in :statuses
                and not exists (
                    select 1 from Review r
                    where r.userId = :userId
                        and r.orderId = o.id
                        and r.productId = p.id)
            order by o.createdAt desc, i.id asc
            """)
    List<ReviewableItemDto> findReviewableItems(@Param("userId") Long userId,
                                                @Param("statuses") Collection<OrderStatus> statuses);
}
