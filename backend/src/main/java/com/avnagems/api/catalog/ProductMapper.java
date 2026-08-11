package com.avnagems.api.catalog;

import com.avnagems.api.catalog.dto.CollectionDto;
import com.avnagems.api.catalog.dto.ImageDto;
import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductSummary;
import com.avnagems.api.catalog.dto.VariantDto;
import com.avnagems.api.common.PricingUtil;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    public ProductSummary toSummary(Product p) {
        ProductVariant rep = representative(p);
        BigDecimal mrp = rep != null ? rep.getMrp() : BigDecimal.ZERO;
        BigDecimal selling = rep != null ? rep.getSellingPrice() : BigDecimal.ZERO;
        return new ProductSummary(
                p.getId(), p.getName(), p.getSlug(), primaryImageUrl(p),
                mrp, selling, PricingUtil.discountPercent(mrp, selling),
                p.getAvgRating(), p.getReviewCount(),
                p.isSellingFast(), p.getTotalStock() == 0);
    }

    public ProductDetail toDetail(Product p, List<Product> related) {
        List<ImageDto> images = p.getImages().stream()
                .sorted(Comparator.comparingInt(ProductImage::getSortOrder))
                .map(i -> new ImageDto(i.getUrl(), i.getSortOrder()))
                .toList();
        List<VariantDto> variants = p.getVariants().stream()
                .map(v -> new VariantDto(v.getId(), v.getLabel(), v.getMrp(), v.getSellingPrice(),
                        PricingUtil.discountPercent(v.getMrp(), v.getSellingPrice()),
                        v.getStockQty(), v.getSku(), v.getStockQty() == 0))
                .toList();
        List<CollectionDto> collections = p.getCollections().stream()
                .sorted(Comparator.comparingInt(Collection::getSortOrder)
                        .thenComparing(Collection::getName))
                .map(c -> new CollectionDto(c.getId(), c.getName(), c.getSlug(),
                        c.getCollectionType(), c.getSortOrder()))
                .toList();
        List<ProductSummary> relatedSummaries = related.stream().map(this::toSummary).toList();
        return new ProductDetail(
                p.getId(), p.getName(), p.getSlug(), p.getDescription(),
                p.getCertificationLabel(), p.getAvgRating(), p.getReviewCount(),
                p.isSellingFast(), p.getTotalStock() == 0,
                images, variants, collections, relatedSummaries);
    }

    private ProductVariant representative(Product p) {
        return p.getVariants().stream()
                .min(Comparator.comparing(ProductVariant::getSellingPrice))
                .orElse(null);
    }

    private String primaryImageUrl(Product p) {
        return p.getImages().stream()
                .min(Comparator.comparingInt(ProductImage::getSortOrder))
                .map(ProductImage::getUrl)
                .orElse(null);
    }
}
