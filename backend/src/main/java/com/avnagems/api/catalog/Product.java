package com.avnagems.api.catalog;

import com.avnagems.api.common.PricingUtil;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "products")
public class Product {

    public static final String DEFAULT_TAX_CATEGORY = "GEMSTONE_JEWELLERY";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "certification_label")
    private String certificationLabel;

    @Column(name = "selling_fast", nullable = false)
    private boolean sellingFast;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "avg_rating", nullable = false)
    private BigDecimal avgRating = BigDecimal.ZERO;

    @Column(name = "review_count", nullable = false)
    private int reviewCount;

    @Column(name = "min_price", nullable = false)
    private BigDecimal minPrice = BigDecimal.ZERO;

    @Column(name = "max_discount_percent", nullable = false)
    private int maxDiscountPercent;

    @Column(name = "total_stock", nullable = false)
    private int totalStock;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    @Column(name = "tax_category", nullable = false)
    private String taxCategory = DEFAULT_TAX_CATEGORY;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductVariant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductImage> images = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "product_collections",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "collection_id"))
    private Set<Collection> collections = new HashSet<>();

    public void addVariant(ProductVariant v) { v.setProduct(this); variants.add(v); }
    public void addImage(ProductImage i) { i.setProduct(this); images.add(i); }
    public void clearVariants() { variants.clear(); }
    public void clearImages() { images.clear(); }

    /** Recompute the denormalized read fields from the current variants. */
    public void recomputeDenormalized() {
        if (variants.isEmpty()) {
            this.minPrice = BigDecimal.ZERO;
            this.maxDiscountPercent = 0;
            this.totalStock = 0;
            return;
        }
        this.minPrice = variants.stream().map(ProductVariant::getSellingPrice)
                .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        this.maxDiscountPercent = variants.stream()
                .mapToInt(v -> PricingUtil.discountPercent(v.getMrp(), v.getSellingPrice()))
                .max().orElse(0);
        this.totalStock = variants.stream().mapToInt(ProductVariant::getStockQty).sum();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCertificationLabel() { return certificationLabel; }
    public void setCertificationLabel(String c) { this.certificationLabel = c; }
    public boolean isSellingFast() { return sellingFast; }
    public void setSellingFast(boolean sellingFast) { this.sellingFast = sellingFast; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public BigDecimal getAvgRating() { return avgRating; }
    public void setAvgRating(BigDecimal avgRating) { this.avgRating = avgRating; }
    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }
    public BigDecimal getMinPrice() { return minPrice; }
    public int getMaxDiscountPercent() { return maxDiscountPercent; }
    public int getTotalStock() { return totalStock; }
    public Instant getCreatedAt() { return createdAt; }
    public String getTaxCategory() { return taxCategory; }
    public void setTaxCategory(String taxCategory) { this.taxCategory = taxCategory; }
    public List<ProductVariant> getVariants() { return variants; }
    public List<ProductImage> getImages() { return images; }
    public Set<Collection> getCollections() { return collections; }
}
