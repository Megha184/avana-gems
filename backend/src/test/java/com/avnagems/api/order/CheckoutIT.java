package com.avnagems.api.order;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.account.Address;
import com.avnagems.api.account.AddressRepository;
import com.avnagems.api.auth.JwtService;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.cart.CartRepository;
import com.avnagems.api.cart.VariantRepository;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
import com.avnagems.api.catalog.ProductVariant;
import com.avnagems.api.coupon.Coupon;
import com.avnagems.api.coupon.CouponRepository;
import com.avnagems.api.coupon.CouponType;
import com.avnagems.api.payment.Payment;
import com.avnagems.api.payment.PaymentRepository;
import com.avnagems.api.payment.PaymentStatus;
import com.avnagems.api.payment.RazorpayClient;
import com.avnagems.api.payment.RazorpayOrder;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class CheckoutIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired VariantRepository variants;
    @Autowired CartRepository carts;
    @Autowired AddressRepository addresses;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired CouponRepository coupons;
    @Autowired JwtService jwt;

    // Deterministic Razorpay boundary: ONLINE placement must not hit the network.
    @MockitoBean RazorpayClient razorpayClient;

    private String customerToken;
    private String otherToken;
    private Long customerUserId;
    private Long addressId;

    // seeded variants
    private Long gemVariantId;      // 3% GST
    private Long taxedVariantId;    // 18% GST (non-mapped category)
    private Long expensiveVariantId; // above COD cap
    private Long cheapVariantId;     // cheap, low stock (for OOS test)

    private Product make(String slug, String sku, String selling, int stock, String taxCategory) {
        Product p = new Product();
        p.setName("P " + slug);
        p.setSlug(slug);
        p.setActive(true);
        p.setTaxCategory(taxCategory);
        ProductVariant v = new ProductVariant();
        v.setLabel("std");
        v.setMrp(new BigDecimal(selling).add(new BigDecimal("200")));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(stock);
        v.setSku(sku);
        p.addVariant(v);
        p.recomputeDenormalized();
        return p;
    }

    private User createUser(String email) {
        User u = new User();
        u.setName("U"); u.setEmail(email); u.setPhone("9999999999");
        u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv"); u.setRole(Role.CUSTOMER);
        return users.save(u);
    }

    private Coupon makeCoupon(String code, CouponType type, String value, Integer usageLimit) {
        Coupon c = new Coupon();
        c.setCode(code);
        c.setType(type);
        c.setValue(new BigDecimal(value));
        c.setMinOrder(BigDecimal.ZERO);
        c.setUsageLimit(usageLimit);
        return coupons.save(c);
    }

    private HttpEntity<Map<String, Object>> body(Map<String, Object> b, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return new HttpEntity<>(b, h);
    }

    private HttpEntity<Void> auth(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return new HttpEntity<>(h);
    }

    private void addToCart(String token, Long variantId, int qty) {
        ResponseEntity<Map> res = rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", qty), token), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @BeforeEach
    void setUp() {
        payments.deleteAll();
        orders.deleteAll();
        carts.deleteAll();
        addresses.deleteAll();
        products.deleteAll();
        coupons.deleteAll();
        users.deleteAll();

        Product gem = products.save(make("ruby", "R-1", "500", 10, "GEMSTONE_JEWELLERY"));
        gemVariantId = gem.getVariants().get(0).getId();

        Product taxed = products.save(make("watch", "W-1", "1000", 5, "COLLECTIBLE"));
        taxedVariantId = taxed.getVariants().get(0).getId();

        Product pricey = products.save(make("crown", "C-1", "6000", 3, "GEMSTONE_JEWELLERY"));
        expensiveVariantId = pricey.getVariants().get(0).getId();

        Product cheap = products.save(make("bead", "B-1", "100", 2, "GEMSTONE_JEWELLERY"));
        cheapVariantId = cheap.getVariants().get(0).getId();

        User customer = createUser("cust@avnagems.in");
        customerUserId = customer.getId();
        customerToken = jwt.issueAccessToken(customer.getId(), customer.getEmail(), Role.CUSTOMER);

        User other = createUser("other@avnagems.in");
        otherToken = jwt.issueAccessToken(other.getId(), other.getEmail(), Role.CUSTOMER);

        Address a = new Address();
        a.setUserId(customerUserId);
        a.setName("Home"); a.setLine1("123 Main St"); a.setLine2("Apt 4");
        a.setCity("Jaipur"); a.setState("Rajasthan"); a.setPincode("302001");
        a.setPhone("9876543210"); a.setDefault(true);
        addressId = addresses.save(a).getId();
    }

    // Case 1
    @Test
    void quoteReturnsBreakdownWithCodFee() {
        addToCart(customerToken, gemVariantId, 2);   // 500*2 = 1000 @3%
        addToCart(customerToken, taxedVariantId, 1); // 1000*1 = 1000 @18%

        ResponseEntity<Map> res = rest.exchange("/api/checkout/quote", HttpMethod.POST,
                body(Map.of("paymentMode", "COD"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map breakdown = (Map) res.getBody().get("breakdown");
        assertThat(new BigDecimal(breakdown.get("subtotal").toString())).isEqualByComparingTo("2000.00");
        assertThat(new BigDecimal(breakdown.get("codFee").toString())).isEqualByComparingTo("50");
        assertThat(new BigDecimal(breakdown.get("total").toString())).isEqualByComparingTo("2050.00");
        // GST backout: 1000@3% = 29.13, 1000@18% = 152.54, COD fee 50@18% = 7.63 => 189.30
        assertThat(new BigDecimal(breakdown.get("gstAmount").toString())).isEqualByComparingTo("189.30");
        assertThat(breakdown.get("codAllowed")).isEqualTo(true);
        List items = (List) res.getBody().get("items");
        assertThat(items).hasSize(2);
    }

    // Read-only quote must not create a cart row for a user who never touched their cart.
    @Test
    void quoteForUserWithNoCartReturnsEmptyAndCreatesNoCart() {
        assertThat(carts.count()).isZero();

        ResponseEntity<Map> res = rest.exchange("/api/checkout/quote", HttpMethod.POST,
                body(Map.of("paymentMode", "COD"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List) res.getBody().get("items")).isEmpty();
        Map breakdown = (Map) res.getBody().get("breakdown");
        assertThat(new BigDecimal(breakdown.get("subtotal").toString())).isEqualByComparingTo("0.00");
        // Empty cart still carries the COD fee, whose GST component (50@18% = 7.63) is broken out.
        assertThat(new BigDecimal(breakdown.get("gstAmount").toString())).isEqualByComparingTo("7.63");

        // The read-only quote must not have inserted a cart row.
        assertThat(carts.count()).isZero();
    }

    // Quote with a coupon: discount applied before the prepaid/COD adjustment,
    // used_count untouched (evaluate never redeems — Requirement 3.10).
    @Test
    void quoteWithCouponAppliesDiscountWithoutRedeeming() {
        Coupon coupon = makeCoupon("SAVE100", CouponType.FLAT, "100", 5);
        addToCart(customerToken, gemVariantId, 2); // subtotal 1000

        ResponseEntity<Map> res = rest.exchange("/api/checkout/quote", HttpMethod.POST,
                body(Map.of("paymentMode", "COD", "couponCode", "save100"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map breakdown = (Map) res.getBody().get("breakdown");
        assertThat(new BigDecimal(breakdown.get("couponDiscount").toString())).isEqualByComparingTo("100.00");
        // total = 1000 − 100 + 50 (COD fee)
        assertThat(new BigDecimal(breakdown.get("total").toString())).isEqualByComparingTo("950.00");

        // Pure read: the quote never increments used_count.
        assertThat(coupons.findById(coupon.getId()).get().getUsedCount()).isZero();
    }

    // Requirement 3.10: a QUOTE with an exhausted coupon still returns the
    // computed discount (no 422); only placement blocks with COUPON_EXHAUSTED.
    @Test
    void quoteWithExhaustedCouponStillReturnsDiscount() {
        Coupon coupon = makeCoupon("ONCE", CouponType.FLAT, "100", 1);
        coupon.setUsedCount(1); // usage_limit reached
        coupons.save(coupon);
        addToCart(customerToken, gemVariantId, 2); // subtotal 1000

        ResponseEntity<Map> res = rest.exchange("/api/checkout/quote", HttpMethod.POST,
                body(Map.of("paymentMode", "COD", "couponCode", "ONCE"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map breakdown = (Map) res.getBody().get("breakdown");
        assertThat(new BigDecimal(breakdown.get("couponDiscount").toString())).isEqualByComparingTo("100.00");
        assertThat(new BigDecimal(breakdown.get("total").toString())).isEqualByComparingTo("950.00");
        // Still a pure read: used_count untouched.
        assertThat(coupons.findById(coupon.getId()).get().getUsedCount()).isEqualTo(1);
    }

    // Cases 2, 3, 4, 5, 6
    @Test
    void placeCodCreatesOrderDecrementsStockClearsCartAndReads() {
        addToCart(customerToken, gemVariantId, 2);
        addToCart(customerToken, taxedVariantId, 1);

        ResponseEntity<Map> place = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD"), customerToken), Map.class);

        // Case 2: response is the OrderCreateResult union — COD carries the order, no payment.
        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(place.getBody().get("payment")).isNull();
        Map order = (Map) place.getBody().get("order");
        assertThat(order.get("status")).isEqualTo("COD_CONFIRMED");
        assertThat(order.get("paymentMode")).isEqualTo("COD");
        assertThat(new BigDecimal(order.get("total").toString())).isEqualByComparingTo("2050.00");
        Map shipTo = (Map) order.get("shipTo");
        assertThat(shipTo.get("name")).isEqualTo("Home");
        assertThat(shipTo.get("line1")).isEqualTo("123 Main St");
        assertThat(shipTo.get("city")).isEqualTo("Jaipur");
        assertThat(shipTo.get("pincode")).isEqualTo("302001");
        List<Map> orderItems = (List<Map>) order.get("items");
        assertThat(orderItems).hasSize(2);
        Long orderId = ((Number) order.get("id")).longValue();

        // Case 3: variant stock decremented and product total_stock recomputed
        assertThat(variants.findById(gemVariantId).get().getStockQty()).isEqualTo(8);
        assertThat(variants.findById(taxedVariantId).get().getStockQty()).isEqualTo(4);
        assertThat(products.findAll().stream().filter(p -> p.getSlug().equals("ruby"))
                .findFirst().get().getTotalStock()).isEqualTo(8);
        assertThat(products.findAll().stream().filter(p -> p.getSlug().equals("watch"))
                .findFirst().get().getTotalStock()).isEqualTo(4);

        // Case 4: cart is now empty
        ResponseEntity<Map> cart = rest.exchange("/api/cart", HttpMethod.GET, auth(customerToken), Map.class);
        assertThat((List) cart.getBody().get("items")).isEmpty();

        // Case 5: order history
        ResponseEntity<List> list = rest.exchange("/api/orders", HttpMethod.GET, auth(customerToken), List.class);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody()).hasSize(1);
        Map summary = (Map) list.getBody().get(0);
        assertThat(((Number) summary.get("itemCount")).intValue()).isEqualTo(3);
        assertThat(new BigDecimal(summary.get("total").toString())).isEqualByComparingTo("2050.00");

        // Case 6: detail for owner, 404 for other user
        ResponseEntity<Map> detail = rest.exchange("/api/orders/" + orderId, HttpMethod.GET,
                auth(customerToken), Map.class);
        assertThat(detail.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) detail.getBody().get("id")).longValue()).isEqualTo(orderId);

        ResponseEntity<Map> denied = rest.exchange("/api/orders/" + orderId, HttpMethod.GET,
                auth(otherToken), Map.class);
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(denied.getBody().get("code")).isEqualTo("ORDER_NOT_FOUND");
    }

    // COD placement with a coupon: discount locked on the order (V5 columns) and the
    // coupon redeemed exactly once inside the placement transaction (Requirement 3.2).
    @Test
    void placeCodWithCouponPersistsDiscountAndRedeems() {
        Coupon coupon = makeCoupon("SAVE100", CouponType.FLAT, "100", 5);
        addToCart(customerToken, gemVariantId, 2); // subtotal 1000

        ResponseEntity<Map> place = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD", "couponCode", "SAVE100"),
                        customerToken), Map.class);

        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map order = (Map) place.getBody().get("order");
        assertThat(order.get("couponCode")).isEqualTo("SAVE100");
        assertThat(new BigDecimal(order.get("couponDiscount").toString())).isEqualByComparingTo("100.00");
        // total = 1000 − 100 + 50 (COD fee)
        assertThat(new BigDecimal(order.get("total").toString())).isEqualByComparingTo("950.00");

        // Coupon lock persisted on the order row and used_count incremented exactly once.
        Long orderId = ((Number) order.get("id")).longValue();
        Order persisted = orders.findById(orderId).get();
        assertThat(persisted.getCouponId()).isEqualTo(coupon.getId());
        assertThat(persisted.getCouponCode()).isEqualTo("SAVE100");
        assertThat(persisted.getCouponDiscount()).isEqualByComparingTo("100.00");
        assertThat(coupons.findById(coupon.getId()).get().getUsedCount()).isEqualTo(1);
    }

    // Exhausted coupon at COD placement: 422 COUPON_EXHAUSTED and nothing persists
    // (Requirement 3.9 — atomic rollback: no order, no stock change).
    @Test
    void exhaustedCouponRejectsCodPlacementAtomically() {
        Coupon coupon = makeCoupon("ONCE", CouponType.FLAT, "100", 1);
        coupon.setUsedCount(1);
        coupons.save(coupon);
        addToCart(customerToken, gemVariantId, 2);

        ResponseEntity<Map> res = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD", "couponCode", "ONCE"),
                        customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(res.getBody().get("code")).isEqualTo("COUPON_EXHAUSTED");
        assertThat(orders.count()).isZero();
        assertThat(variants.findById(gemVariantId).get().getStockQty()).isEqualTo(10);
    }

    // Case 7 (reworked for task 9.1): ONLINE placement persists a PENDING_PAYMENT order
    // WITHOUT touching stock, initiates payment, and returns { order, payment }
    // (Requirement 1.7). Stock moves only at the PAID transition.
    @Test
    void onlinePlacementPersistsPendingOrderWithoutStockAndReturnsInitFields() {
        when(razorpayClient.createOrder(anyLong(), anyString(), anyString()))
                .thenAnswer(inv -> new RazorpayOrder(
                        "order_test123", "created", inv.getArgument(0, Long.class), "INR",
                        inv.getArgument(1, String.class)));

        addToCart(customerToken, gemVariantId, 2); // subtotal 1000, prepaid 5% → total 950.00

        ResponseEntity<Map> place = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "ONLINE"), customerToken), Map.class);

        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map order = (Map) place.getBody().get("order");
        assertThat(order.get("status")).isEqualTo("PENDING_PAYMENT");
        assertThat(order.get("paymentMode")).isEqualTo("ONLINE");
        assertThat(new BigDecimal(order.get("prepaidDiscount").toString())).isEqualByComparingTo("50.00");
        assertThat(new BigDecimal(order.get("total").toString())).isEqualByComparingTo("950.00");

        // Payment init fields for the Razorpay checkout (public key id only).
        Map payment = (Map) place.getBody().get("payment");
        assertThat(payment.get("razorpayOrderId")).isEqualTo("order_test123");
        assertThat(payment.get("keyId")).isEqualTo("rzp_test_dummykeyid");
        assertThat(((Number) payment.get("amountPaise")).longValue()).isEqualTo(95_000L);
        assertThat(payment.get("currency")).isEqualTo("INR");
        Long orderId = ((Number) order.get("id")).longValue();
        assertThat(((Number) payment.get("orderId")).longValue()).isEqualTo(orderId);

        // No stock movement at ONLINE placement.
        assertThat(variants.findById(gemVariantId).get().getStockQty()).isEqualTo(10);

        // Exactly one CREATED payments row linked to the Razorpay order id.
        List<Payment> rows = payments.findAll();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getOrderId()).isEqualTo(orderId);
        assertThat(rows.get(0).getStatus()).isEqualTo(PaymentStatus.CREATED);
        assertThat(rows.get(0).getRazorpayOrderId()).isEqualTo("order_test123");

        // Cart stays intact until payment is actually confirmed PAID (prevents losing cart on failed attempts).
        ResponseEntity<Map> cart = rest.exchange("/api/cart", HttpMethod.GET, auth(customerToken), Map.class);
        assertThat((List) cart.getBody().get("items")).hasSize(1);
    }

    // Case 8
    @Test
    void emptyCartRejected() {
        ResponseEntity<Map> res = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD"), customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().get("code")).isEqualTo("CART_EMPTY");
    }

    // Case 9: OUT_OF_STOCK rolls back everything
    @Test
    void outOfStockRollsBackAllDecrementsAndCreatesNoOrder() {
        // gem (500x2=1000) succeeds; cheap bead (stock 2, qty 5) fails. Subtotal 1500 < cap.
        addToCart(customerToken, gemVariantId, 2);   // stock 10, would succeed
        addToCart(customerToken, cheapVariantId, 5); // stock 2, fails

        ResponseEntity<Map> res = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("OUT_OF_STOCK");

        // No stock change on either variant (rollback of any prior decrement)
        assertThat(variants.findById(gemVariantId).get().getStockQty()).isEqualTo(10);
        assertThat(variants.findById(cheapVariantId).get().getStockQty()).isEqualTo(2);
        assertThat(products.findAll().stream().filter(p -> p.getSlug().equals("ruby"))
                .findFirst().get().getTotalStock()).isEqualTo(10);
        assertThat(products.findAll().stream().filter(p -> p.getSlug().equals("bead"))
                .findFirst().get().getTotalStock()).isEqualTo(2);

        // No order row created
        assertThat(orders.count()).isZero();
    }

    // Case 10: COD not available above cap (design error table: 422 COD_NOT_AVAILABLE)
    @Test
    void codRejectedAboveCap() {
        addToCart(customerToken, expensiveVariantId, 1); // 6000 > 5000 cap

        ResponseEntity<Map> res = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD"), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(res.getBody().get("code")).isEqualTo("COD_NOT_AVAILABLE");
        assertThat(orders.count()).isZero();
    }
}
