package com.avnagems.api.order;

import com.avnagems.api.catalog.ProductVariant;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variant_id")
    private ProductVariant variant;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "variant_label", nullable = false)
    private String variantLabel;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private int qty;

    @Column(name = "unit_mrp", nullable = false)
    private BigDecimal unitMrp;

    @Column(name = "unit_selling_price", nullable = false)
    private BigDecimal unitSellingPrice;

    @Column(name = "gst_rate_percent", nullable = false)
    private BigDecimal gstRatePercent;

    @Column(name = "line_total", nullable = false)
    private BigDecimal lineTotal;

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }
    public ProductVariant getVariant() { return variant; }
    public void setVariant(ProductVariant variant) { this.variant = variant; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getVariantLabel() { return variantLabel; }
    public void setVariantLabel(String variantLabel) { this.variantLabel = variantLabel; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }
    public BigDecimal getUnitMrp() { return unitMrp; }
    public void setUnitMrp(BigDecimal unitMrp) { this.unitMrp = unitMrp; }
    public BigDecimal getUnitSellingPrice() { return unitSellingPrice; }
    public void setUnitSellingPrice(BigDecimal unitSellingPrice) { this.unitSellingPrice = unitSellingPrice; }
    public BigDecimal getGstRatePercent() { return gstRatePercent; }
    public void setGstRatePercent(BigDecimal gstRatePercent) { this.gstRatePercent = gstRatePercent; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public void setLineTotal(BigDecimal lineTotal) { this.lineTotal = lineTotal; }
}
