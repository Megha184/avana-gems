package com.avnagems.api.catalog;

import com.avnagems.api.catalog.CatalogService.ProductQuery;
import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductSummary;
import com.avnagems.api.common.PageResponse;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/products")
    public PageResponse<ProductSummary> list(
            @RequestParam(required = false) String collection,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return catalog.listProducts(
                new ProductQuery(collection, minPrice, maxPrice, inStock, sort, page, size));
    }

    @GetMapping("/api/products/{slug}")
    public ProductDetail get(@PathVariable String slug) {
        return catalog.getProduct(slug);
    }
}
