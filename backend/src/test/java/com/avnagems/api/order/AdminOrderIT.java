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
import com.avnagems.api.payment.Payment;
import com.avnagems.api.payment.PaymentRepository;
import com.avnagems.api.payment.PaymentStatus;
import com.avnagems.api.payment.RazorpayClient;
import com.avnagems.api.payment.RazorpayOrder;
import com.avnagems.api.payment.RazorpayRefund;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Integration coverage for the admin order management REST layer
 * ({@link AdminOrderController}): paginated/filtered listing, order detail
 * with computed {@code nextTransitions}, admin-driven status transitions
 * (including the FULFILLED -> SHIPPED tracking guard and illegal-pair
 * rejection), refund delegation, and the {@code /api/admin/**} role gate.
 */
class AdminOrderIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired VariantRepository variants;
    @Autowired CartRepository carts;
    @Autowired AddressRepository addresses;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired JwtService jwt;

    @MockitoBean RazorpayClient razorpayClient;

    private String adminToken;
    private String customerToken;
    private Long customerUserId;
    private Long addressId;
    private Long variantId;

    private User createUser(String email, Role role) {
        User u = new User();
        u.setName("U"); u.setEmail(email); u.setPhone("9999999999");
        u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv"); u.setRole(role);
        return users.save(u);
    }

    private HttpEntity<Map<String, Object>> body(Map<String, Object> b, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return new HttpEntity<>(b, h);
    }

    private HttpEntity<Void> auth(String token) {
        HttpHeaders h = new HttpHeaders();
        if (token != null) h.setBearerAuth(token);
        return new HttpEntity<>(h);
    }

    private void addToCart(String token, Long variantId, int qty) {
        ResponseEntity<Map> res = rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", qty), token), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** Places a COD order for the customer and returns its id (status COD_CONFIRMED). */
    private Long placeCodOrder(int qty) {
        addToCart(customerToken, variantId, qty);
        ResponseEntity<Map> place = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "COD"), customerToken), Map.class);
        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map order = (Map) place.getBody().get("order");
        return ((Number) order.get("id")).longValue();
    }

    /** Places an ONLINE order and directly marks it PAID with a CAPTURED payment (test setup only). */
    private Long placePaidOnlineOrder(int qty) {
        when(razorpayClient.createOrder(anyLong(), anyString(), anyString()))
                .thenAnswer(inv -> new RazorpayOrder(
                        "order_" + System.nanoTime(), "created",
                        inv.getArgument(0, Long.class), "INR", inv.getArgument(1, String.class)));

        addToCart(customerToken, variantId, qty);
        ResponseEntity<Map> place = rest.exchange("/api/orders", HttpMethod.POST,
                body(Map.of("addressId", addressId, "paymentMode", "ONLINE"), customerToken), Map.class);
        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map order = (Map) place.getBody().get("order");
        Long orderId = ((Number) order.get("id")).longValue();

        Order persisted = orders.findById(orderId).orElseThrow();
        persisted.setStatus(OrderStatus.PAID);
        orders.save(persisted);

        Payment payment = payments.findByOrderId(orderId).orElseThrow();
        payment.setStatus(PaymentStatus.CAPTURED);
        payment.setRazorpayPaymentId("pay_" + System.nanoTime());
        payments.save(payment);
        return orderId;
    }

    @BeforeEach
    void setUp() {
        payments.deleteAll();
        orders.deleteAll();
        carts.deleteAll();
        addresses.deleteAll();
        products.deleteAll();
        users.deleteAll();

        Product product = new Product();
        product.setName("Ruby");
        product.setSlug("ruby");
        product.setActive(true);
        product.setTaxCategory("GEMSTONE_JEWELLERY");
        ProductVariant v = new ProductVariant();
        v.setLabel("std");
        v.setMrp(new BigDecimal("700"));
        v.setSellingPrice(new BigDecimal("500"));
        v.setStockQty(50);
        v.setSku("R-1");
        product.addVariant(v);
        product.recomputeDenormalized();
        product = products.save(product);
        variantId = product.getVariants().get(0).getId();

        User customer = createUser("cust@avnagems.in", Role.CUSTOMER);
        customerUserId = customer.getId();
        customerToken = jwt.issueAccessToken(customer.getId(), customer.getEmail(), Role.CUSTOMER);

        User admin = createUser("admin@avnagems.in", Role.ADMIN);
        adminToken = jwt.issueAccessToken(admin.getId(), admin.getEmail(), Role.ADMIN);

        Address a = new Address();
        a.setUserId(customerUserId);
        a.setName("Home"); a.setLine1("123 Main St"); a.setLine2(null);
        a.setCity("Jaipur"); a.setState("Rajasthan"); a.setPincode("302001");
        a.setPhone("9876543210"); a.setDefault(true);
        addressId = addresses.save(a).getId();
    }

    @Test
    void listReturnsPagedSummariesWithCustomerEmail() {
        Long orderId = placeCodOrder(1);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders?page=0&size=10",
                HttpMethod.GET, auth(adminToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) res.getBody().get("totalElements")).longValue()).isEqualTo(1);
        List<Map> content = (List<Map>) res.getBody().get("content");
        assertThat(content).hasSize(1);
        Map row = content.get(0);
        assertThat(((Number) row.get("id")).longValue()).isEqualTo(orderId);
        assertThat(row.get("status")).isEqualTo("COD_CONFIRMED");
        assertThat(row.get("paymentMode")).isEqualTo("COD");
        assertThat(row.get("customerEmail")).isEqualTo("cust@avnagems.in");
        assertThat(((Number) row.get("itemCount")).intValue()).isEqualTo(1);
        assertThat(row.get("total")).isNotNull();
        assertThat(row.get("createdAt")).isNotNull();
    }

    @Test
    void listFiltersByStatusAndPaymentMode() {
        placeCodOrder(1);
        placePaidOnlineOrder(1);

        ResponseEntity<Map> codOnly = rest.exchange("/api/admin/orders?status=COD_CONFIRMED",
                HttpMethod.GET, auth(adminToken), Map.class);
        assertThat(((Number) codOnly.getBody().get("totalElements")).longValue()).isEqualTo(1);
        assertThat(((List<Map>) codOnly.getBody().get("content")).get(0).get("paymentMode"))
                .isEqualTo("COD");

        ResponseEntity<Map> onlineOnly = rest.exchange("/api/admin/orders?paymentMode=ONLINE",
                HttpMethod.GET, auth(adminToken), Map.class);
        assertThat(((Number) onlineOnly.getBody().get("totalElements")).longValue()).isEqualTo(1);
        assertThat(((List<Map>) onlineOnly.getBody().get("content")).get(0).get("status"))
                .isEqualTo("PAID");

        ResponseEntity<Map> combined = rest.exchange(
                "/api/admin/orders?status=PAID&paymentMode=COD",
                HttpMethod.GET, auth(adminToken), Map.class);
        assertThat(((Number) combined.getBody().get("totalElements")).longValue()).isZero();
    }

    @Test
    void listPaginatesResults() {
        placeCodOrder(1);
        placeCodOrder(1);
        placeCodOrder(1);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders?page=0&size=2",
                HttpMethod.GET, auth(adminToken), Map.class);

        assertThat(((Number) res.getBody().get("totalElements")).longValue()).isEqualTo(3);
        assertThat(((Number) res.getBody().get("totalPages")).intValue()).isEqualTo(2);
        assertThat((List<Map>) res.getBody().get("content")).hasSize(2);
    }

    @Test
    void detailIncludesNextTransitionsForKnownStatus() {
        Long orderId = placeCodOrder(1);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/" + orderId,
                HttpMethod.GET, auth(adminToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("status")).isEqualTo("COD_CONFIRMED");
        assertThat(res.getBody().get("customerEmail")).isEqualTo("cust@avnagems.in");
        List<String> next = (List<String>) res.getBody().get("nextTransitions");
        assertThat(next).containsExactlyInAnyOrder("FULFILLED", "CANCELLED");
        Map shipTo = (Map) res.getBody().get("shipTo");
        assertThat(shipTo.get("city")).isEqualTo("Jaipur");
        assertThat((List) res.getBody().get("items")).hasSize(1);
        // Req 1.3: the manual-review flag is present and defaults to false.
        assertThat(res.getBody()).containsKey("needsManualReview");
        assertThat(res.getBody().get("needsManualReview")).isEqualTo(false);
        assertThat(res.getBody().get("needsManualReviewReason")).isNull();
    }

    @Test
    void detailNextTransitionsEmptyForTerminalStatus() {
        Long orderId = placeCodOrder(1);
        Order order = orders.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.COD_SETTLED);
        orders.save(order);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/" + orderId,
                HttpMethod.GET, auth(adminToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("status")).isEqualTo("COD_SETTLED");
        assertThat((List) res.getBody().get("nextTransitions")).isEmpty();
    }

    @Test
    void detailUnknownOrderReturns404() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/999999",
                HttpMethod.GET, auth(adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("ORDER_NOT_FOUND");
    }

    @Test
    void transitionHappyPathAppliesStatusChange() {
        Long orderId = placeCodOrder(1);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/" + orderId + "/transition",
                HttpMethod.POST, body(Map.of("target", "FULFILLED"), adminToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("status")).isEqualTo("FULFILLED");
        assertThat(orders.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.FULFILLED);
    }

    @Test
    void fulfilledToShippedRequiresTrackingRefAndCourier() {
        Long orderId = placeCodOrder(1);
        rest.exchange("/api/admin/orders/" + orderId + "/transition", HttpMethod.POST,
                body(Map.of("target", "FULFILLED"), adminToken), Map.class);

        ResponseEntity<Map> missing = rest.exchange("/api/admin/orders/" + orderId + "/transition",
                HttpMethod.POST, body(Map.of("target", "SHIPPED"), adminToken), Map.class);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missing.getBody().get("code")).isEqualTo("TRACKING_INVALID");

        ResponseEntity<Map> ok = rest.exchange("/api/admin/orders/" + orderId + "/transition",
                HttpMethod.POST, body(Map.of("target", "SHIPPED",
                        "trackingRef", "TRK-123", "courier", "BlueDart"), adminToken), Map.class);
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getBody().get("status")).isEqualTo("SHIPPED");

        ResponseEntity<Map> detail = rest.exchange("/api/admin/orders/" + orderId,
                HttpMethod.GET, auth(adminToken), Map.class);
        assertThat(detail.getBody().get("trackingRef")).isEqualTo("TRK-123");
        assertThat(detail.getBody().get("courier")).isEqualTo("BlueDart");
    }

    @Test
    void illegalTransitionRejectedWith422() {
        Long orderId = placeCodOrder(1);

        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/" + orderId + "/transition",
                HttpMethod.POST, body(Map.of("target", "SHIPPED"), adminToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(res.getBody().get("code")).isEqualTo("INVALID_STATUS_TRANSITION");
    }

    @Test
    void refundDelegatesToPaymentServiceAndReturns204() {
        Long orderId = placePaidOnlineOrder(1);
        when(razorpayClient.createRefund(anyString(), any()))
                .thenReturn(new RazorpayRefund("rfnd_1", "pay_x", 50000, "pending"));

        ResponseEntity<Void> res = rest.exchange("/api/admin/orders/" + orderId + "/refund",
                HttpMethod.POST, body(Map.of("reason", "customer request"), adminToken), Void.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Payment payment = payments.findByOrderId(orderId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
    }

    @Test
    void refundUnknownOrderReturns404() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/orders/999999/refund",
                HttpMethod.POST, body(Map.of(), adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("ORDER_NOT_FOUND");
    }

    @Test
    void nonAdminForbiddenOnAllEndpoints() {
        Long orderId = placeCodOrder(1);

        assertThat(rest.exchange("/api/admin/orders", HttpMethod.GET, auth(customerToken), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(rest.exchange("/api/admin/orders/" + orderId, HttpMethod.GET, auth(customerToken), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(rest.exchange("/api/admin/orders/" + orderId + "/transition", HttpMethod.POST,
                body(Map.of("target", "FULFILLED"), customerToken), Map.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(rest.exchange("/api/admin/orders/" + orderId + "/refund", HttpMethod.POST,
                body(Map.of(), customerToken), Map.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unauthenticatedRejectedWith401() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/orders", HttpMethod.GET,
                auth(null), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
