package com.avnagems.api.catalog;

import com.avnagems.api.catalog.dto.CollectionDetailResponse;
import com.avnagems.api.catalog.dto.CollectionDto;
import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductSummary;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private static final int MAX_PAGE_SIZE = 48;
    private static final int DEFAULT_PAGE_SIZE = 12;
    private static final String CODE_COLLECTION_NOT_FOUND = "COLLECTION_NOT_FOUND";
    private static final String CODE_PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND";
    private static final int RELATED_LIMIT = 8;

    private final ProductRepository products;
    private final CollectionRepository collections;
    private final ProductMapper mapper;

    public CatalogService(ProductRepository products, CollectionRepository collections,
                          ProductMapper mapper) {
        this.products = products;
        this.collections = collections;
        this.mapper = mapper;
    }

    public record ProductQuery(String collectionSlug, BigDecimal minPrice, BigDecimal maxPrice,
                               boolean inStock, String sort, int page, int size) {}

    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> listProducts(ProductQuery q) {
        Long collectionId = null;
        if (q.collectionSlug() != null && !q.collectionSlug().isBlank()) {
            collectionId = collections.findBySlug(q.collectionSlug())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                            CODE_COLLECTION_NOT_FOUND, "No collection with that slug"))
                    .getId();
        }
        Pageable pageable = PageRequest.of(
                Math.max(0, q.page()), clampSize(q.size()), sortFor(q.sort()));
        Page<Product> page = products.search(
                collectionId, q.minPrice(), q.maxPrice(), q.inStock(), pageable);
        return PageResponse.of(page.map(mapper::toSummary));
    }

    @Transactional(readOnly = true)
    public List<CollectionDto> listCollections() {
        return collections.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(this::toCollectionDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public CollectionDetailResponse getCollection(String slug, String sort, int page, int size) {
        Collection collection = collections.findBySlug(slug)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_COLLECTION_NOT_FOUND, "No collection with that slug"));
        var productsPage = listProducts(new ProductQuery(slug, null, null, false, sort, page, size));
        return new CollectionDetailResponse(toCollectionDto(collection), productsPage);
    }

    @Transactional(readOnly = true)
    public ProductDetail getProduct(String slug) {
        Product product = products.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_PRODUCT_NOT_FOUND, "No product with that slug"));
        var related = products.findRelated(product.getId(), PageRequest.of(0, RELATED_LIMIT));
        return mapper.toDetail(product, related);
    }

    private CollectionDto toCollectionDto(Collection collection) {
        return new CollectionDto(collection.getId(), collection.getName(), collection.getSlug(),
                collection.getCollectionType(), collection.getSortOrder());
    }

    private int clampSize(int size) {
        if (size <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Sort sortFor(String sort) {
        return switch (sort == null ? "" : sort) {
            case "price_asc" -> Sort.by("minPrice").ascending();
            case "price_desc" -> Sort.by("minPrice").descending();
            case "rating" -> Sort.by(Sort.Order.desc("avgRating"), Sort.Order.desc("reviewCount"));
            default -> Sort.by("id").descending(); // newest first
        };
    }
}
