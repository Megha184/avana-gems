package com.avnagems.api.cart;

import com.avnagems.api.catalog.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VariantRepository extends JpaRepository<ProductVariant, Long> {
}
