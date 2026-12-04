package com.avnagems.api.catalog;

import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "collections")
    Optional<Product> findBySlugAndActiveTrue(String slug);

    boolean existsBySlug(String slug);

    @Query("SELECT (count(v) > 0) FROM ProductVariant v WHERE v.sku = :sku")
    boolean existsByVariantsSku(String sku);

    @Query("""
        SELECT p FROM Product p
        WHERE p.active = true
          AND (:collectionId IS NULL OR :collectionId IN
                (SELECT c.id FROM Product pp JOIN pp.collections c WHERE pp = p))
          AND (:minPrice IS NULL OR p.minPrice >= :minPrice)
          AND (:maxPrice IS NULL OR p.minPrice <= :maxPrice)
          AND (:inStock = false OR p.totalStock > 0)
          AND (:query IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%'))
                OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')))
        """)
    Page<Product> search(@Param("collectionId") Long collectionId,
                         @Param("minPrice") BigDecimal minPrice,
                         @Param("maxPrice") BigDecimal maxPrice,
                         @Param("inStock") boolean inStock,
                         @Param("query") String query,
                         Pageable pageable);

    @Query("""
        SELECT DISTINCT p FROM Product p JOIN p.collections c
        WHERE p.active = true AND p.id <> :productId
          AND c.id IN (SELECT c2.id FROM Product self JOIN self.collections c2
                       WHERE self.id = :productId)
        ORDER BY p.id DESC
        """)
    java.util.List<Product> findRelated(@Param("productId") Long productId, Pageable pageable);
}
