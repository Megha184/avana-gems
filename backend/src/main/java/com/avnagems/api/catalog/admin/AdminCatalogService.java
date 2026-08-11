package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.*;
import com.avnagems.api.catalog.dto.CollectionDto;
import com.avnagems.api.catalog.dto.CollectionWriteRequest;
import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductWriteRequest;
import com.avnagems.api.catalog.dto.ProductWriteRequest.ImageWrite;
import com.avnagems.api.catalog.dto.ProductWriteRequest.VariantWrite;
import com.avnagems.api.common.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCatalogService {

    private static final String CODE_SLUG_TAKEN = "SLUG_TAKEN";
    private static final String CODE_SKU_TAKEN = "SKU_TAKEN";
    private static final String CODE_UNKNOWN_COLLECTION = "UNKNOWN_COLLECTION";
    private static final String CODE_PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND";
    private static final String CODE_COLLECTION_NOT_FOUND = "COLLECTION_NOT_FOUND";

    private final ProductRepository products;
    private final CollectionRepository collections;
    private final ProductMapper mapper;

    public AdminCatalogService(ProductRepository products, CollectionRepository collections,
                               ProductMapper mapper) {
        this.products = products;
        this.collections = collections;
        this.mapper = mapper;
    }

    @Transactional
    public ProductDetail create(ProductWriteRequest req) {
        checkNoDuplicateSkusInRequest(req.variants());
        if (products.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        for (VariantWrite v : req.variants()) {
            if (products.existsByVariantsSku(v.sku())) {
                throw new ApiException(HttpStatus.CONFLICT, CODE_SKU_TAKEN,
                        "SKU already in use: " + v.sku());
            }
        }
        Product p = new Product();
        apply(p, req);
        products.save(p);
        return mapper.toDetail(p, List.of());
    }

    @Transactional
    public ProductDetail update(Long id, ProductWriteRequest req) {
        checkNoDuplicateSkusInRequest(req.variants());
        Product p = products.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_PRODUCT_NOT_FOUND, "No product with that id"));
        if (!p.getSlug().equals(req.slug()) && products.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        Set<String> currentSkus = new HashSet<>();
        p.getVariants().forEach(v -> currentSkus.add(v.getSku()));
        for (VariantWrite v : req.variants()) {
            if (!currentSkus.contains(v.sku()) && products.existsByVariantsSku(v.sku())) {
                throw new ApiException(HttpStatus.CONFLICT, CODE_SKU_TAKEN,
                        "SKU already in use: " + v.sku());
            }
        }
        p.clearVariants();
        p.clearImages();
        p.getCollections().clear();
        // Force the orphan-removal deletes to flush before apply() re-inserts variants/images,
        // otherwise Hibernate may order the insert before the delete within the same flush and
        // trip the unique constraint on sku/slug when the admin edit reuses the same value.
        products.flush();
        apply(p, req);
        return mapper.toDetail(p, List.of());
    }

    /** Reject requests whose variants list contains the same SKU more than once. */
    private void checkNoDuplicateSkusInRequest(List<VariantWrite> variants) {
        Set<String> seen = new HashSet<>();
        for (VariantWrite v : variants) {
            if (!seen.add(v.sku())) {
                throw new ApiException(HttpStatus.CONFLICT, CODE_SKU_TAKEN,
                        "Duplicate SKU in request: " + v.sku());
            }
        }
    }

    /** Copy request fields onto the product graph and recompute denormalized read fields. */
    private void apply(Product p, ProductWriteRequest req) {
        p.setName(req.name());
        p.setSlug(req.slug());
        p.setDescription(req.description());
        p.setCertificationLabel(req.certificationLabel());
        p.setSellingFast(req.sellingFast());
        p.setActive(req.active());
        p.setTaxCategory((req.taxCategory() == null || req.taxCategory().isBlank())
                ? Product.DEFAULT_TAX_CATEGORY
                : req.taxCategory());
        for (VariantWrite v : req.variants()) {
            ProductVariant variant = new ProductVariant();
            variant.setLabel(v.label());
            variant.setMrp(v.mrp());
            variant.setSellingPrice(v.sellingPrice());
            variant.setStockQty(v.stockQty());
            variant.setSku(v.sku());
            p.addVariant(variant);
        }
        if (req.images() != null) {
            for (ImageWrite i : req.images()) {
                ProductImage image = new ProductImage();
                image.setUrl(i.url());
                image.setSortOrder(i.sortOrder());
                p.addImage(image);
            }
        }
        if (req.collectionSlugs() != null) {
            for (String slug : req.collectionSlugs()) {
                Collection c = collections.findBySlug(slug)
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                                CODE_UNKNOWN_COLLECTION, "Unknown collection: " + slug));
                p.getCollections().add(c);
            }
        }
        p.recomputeDenormalized();
    }

    @Transactional
    public CollectionDto createCollection(CollectionWriteRequest req) {
        if (collections.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        Collection c = new Collection();
        applyCollection(c, req);
        collections.save(c);
        return toDto(c);
    }

    @Transactional
    public CollectionDto updateCollection(Long id, CollectionWriteRequest req) {
        Collection c = collections.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_COLLECTION_NOT_FOUND, "No collection with that id"));
        if (!c.getSlug().equals(req.slug()) && collections.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        applyCollection(c, req);
        return toDto(c);
    }

    private void applyCollection(Collection c, CollectionWriteRequest req) {
        c.setName(req.name());
        c.setSlug(req.slug());
        c.setCollectionType(req.collectionType());
        c.setSortOrder(req.sortOrder());
        c.setActive(req.active());
    }

    private CollectionDto toDto(Collection c) {
        return new CollectionDto(
                c.getId(), c.getName(), c.getSlug(), c.getCollectionType(), c.getSortOrder());
    }
}
