package com.avnagems.api.order;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "guest_email", length = 255)
    private String guestEmail;

    @Column(name = "guest_token_hash", length = 64)
    private String guestTokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false)
    private PaymentMode paymentMode;

    @Column(nullable = false)
    private BigDecimal subtotal;

    @Column(name = "gst_amount", nullable = false)
    private BigDecimal gstAmount;

    @Column(name = "cod_fee", nullable = false)
    private BigDecimal codFee = BigDecimal.ZERO;

    @Column(name = "prepaid_discount", nullable = false)
    private BigDecimal prepaidDiscount = BigDecimal.ZERO;

    @Column(nullable = false)
    private BigDecimal total;

    // V5 coupon columns: the coupon locked at placement (null when no coupon was applied).
    @Column(name = "coupon_id")
    private Long couponId;

    @Column(name = "coupon_code", length = 40)
    private String couponCode;

    @Column(name = "coupon_discount", nullable = false)
    private BigDecimal couponDiscount = BigDecimal.ZERO;

    @Column(name = "ship_name", nullable = false)
    private String shipName;

    @Column(name = "ship_line1", nullable = false)
    private String shipLine1;

    @Column(name = "ship_line2")
    private String shipLine2;

    @Column(name = "ship_city", nullable = false)
    private String shipCity;

    @Column(name = "ship_state", nullable = false)
    private String shipState;

    @Column(name = "ship_pincode", nullable = false)
    private String shipPincode;

    @Column(name = "ship_phone", nullable = false)
    private String shipPhone;

    // Written only via the guarded JDBC UPDATE in OrderService.transition
    // (FULFILLED -> SHIPPED); mapped here read-only so admin reads can use it.
    @Column(name = "tracking_ref", insertable = false, updatable = false)
    private String trackingRef;

    @Column(name = "courier", insertable = false, updatable = false)
    private String courier;

    // Written only via the guarded JDBC UPDATE in PaymentService when a stock
    // decrement or coupon redemption fails at the PAID transition (Req 1.3);
    // mapped read-only so admin reads surface the flag.
    @Column(name = "needs_manual_review", insertable = false, updatable = false)
    private boolean needsManualReview;

    @Column(name = "needs_manual_review_reason", insertable = false, updatable = false)
    private String needsManualReviewReason;

    @Column(name = "clear_cart_on_paid", nullable = false)
    private boolean clearCartOnPaid;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getGuestEmail() { return guestEmail; }
    public void setGuestEmail(String guestEmail) { this.guestEmail = guestEmail; }
    public String getGuestTokenHash() { return guestTokenHash; }
    public void setGuestTokenHash(String guestTokenHash) { this.guestTokenHash = guestTokenHash; }
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }
    public PaymentMode getPaymentMode() { return paymentMode; }
    public void setPaymentMode(PaymentMode paymentMode) { this.paymentMode = paymentMode; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getGstAmount() { return gstAmount; }
    public void setGstAmount(BigDecimal gstAmount) { this.gstAmount = gstAmount; }
    public BigDecimal getCodFee() { return codFee; }
    public void setCodFee(BigDecimal codFee) { this.codFee = codFee; }
    public BigDecimal getPrepaidDiscount() { return prepaidDiscount; }
    public void setPrepaidDiscount(BigDecimal prepaidDiscount) { this.prepaidDiscount = prepaidDiscount; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }
    public String getCouponCode() { return couponCode; }
    public void setCouponCode(String couponCode) { this.couponCode = couponCode; }
    public BigDecimal getCouponDiscount() { return couponDiscount; }
    public void setCouponDiscount(BigDecimal couponDiscount) { this.couponDiscount = couponDiscount; }
    public String getShipName() { return shipName; }
    public void setShipName(String shipName) { this.shipName = shipName; }
    public String getShipLine1() { return shipLine1; }
    public void setShipLine1(String shipLine1) { this.shipLine1 = shipLine1; }
    public String getShipLine2() { return shipLine2; }
    public void setShipLine2(String shipLine2) { this.shipLine2 = shipLine2; }
    public String getShipCity() { return shipCity; }
    public void setShipCity(String shipCity) { this.shipCity = shipCity; }
    public String getShipState() { return shipState; }
    public void setShipState(String shipState) { this.shipState = shipState; }
    public String getShipPincode() { return shipPincode; }
    public void setShipPincode(String shipPincode) { this.shipPincode = shipPincode; }
    public String getShipPhone() { return shipPhone; }
    public void setShipPhone(String shipPhone) { this.shipPhone = shipPhone; }
    public String getTrackingRef() { return trackingRef; }
    public String getCourier() { return courier; }
    public boolean isNeedsManualReview() { return needsManualReview; }
    public String getNeedsManualReviewReason() { return needsManualReviewReason; }
    public boolean isClearCartOnPaid() { return clearCartOnPaid; }
    public void setClearCartOnPaid(boolean clearCartOnPaid) { this.clearCartOnPaid = clearCartOnPaid; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderItem> getItems() { return items; }
}
