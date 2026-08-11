package com.avnagems.api.order;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
import com.avnagems.api.catalog.ProductVariant;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

class OrderRepositoryIT extends AbstractIntegrationTest {

    @Autowired OrderRepository orders;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired EntityManager entityManager;

    private Long userId;
    private Long otherUserId;
    private ProductVariant variant;

    private Product make(String slug, String sku, String selling, int stock) {
        Product p = new Product();
        p.setName("P " + slug);
        p.setSlug(slug);
        p.setActive(true);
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

    @BeforeEach
    void seed() {
        orders.deleteAll();
        products.deleteAll();
        users.deleteAll();

        String suffix = UUID.randomUUID().toString();

        User u = new User();
        u.setName("Buyer One");
        u.setEmail("buyer1-" + suffix + "@example.com");
        u.setPhone("9876543210");
        u.setPasswordHash("hash");
        userId = users.save(u).getId();

        User other = new User();
        other.setName("Buyer Two");
        other.setEmail("buyer2-" + suffix + "@example.com");
        other.setPhone("9876543211");
        other.setPasswordHash("hash");
        otherUserId = users.save(other).getId();

        Product product = make("ruby-ring-" + suffix, "RR-" + suffix, "1500", 10);
        products.save(product);
        variant = product.getVariants().get(0);
    }

    private Order buildOrder(Long forUserId) {
        Order order = new Order();
        order.setUserId(forUserId);
        order.setStatus(OrderStatus.COD_CONFIRMED);
        order.setPaymentMode(PaymentMode.COD);
        order.setSubtotal(new BigDecimal("3000.00"));
        order.setGstAmount(new BigDecimal("90.00"));
        order.setCodFee(new BigDecimal("50.00"));
        order.setPrepaidDiscount(BigDecimal.ZERO);
        order.setTotal(new BigDecimal("3140.00"));
        order.setShipName("Buyer One");
        order.setShipLine1("221B Baker Street");
        order.setShipLine2("Near Park");
        order.setShipCity("Mumbai");
        order.setShipState("Maharashtra");
        order.setShipPincode("400001");
        order.setShipPhone("9876543210");

        OrderItem item1 = new OrderItem();
        item1.setVariant(variant);
        item1.setProductName("Ruby Ring");
        item1.setVariantLabel("std");
        item1.setSku("RR-1");
        item1.setQty(1);
        item1.setUnitMrp(new BigDecimal("1700.00"));
        item1.setUnitSellingPrice(new BigDecimal("1500.00"));
        item1.setGstRatePercent(new BigDecimal("3.00"));
        item1.setLineTotal(new BigDecimal("1545.00"));
        order.addItem(item1);

        OrderItem item2 = new OrderItem();
        item2.setVariant(variant);
        item2.setProductName("Ruby Ring");
        item2.setVariantLabel("std");
        item2.setSku("RR-1");
        item2.setQty(1);
        item2.setUnitMrp(new BigDecimal("1700.00"));
        item2.setUnitSellingPrice(new BigDecimal("1500.00"));
        item2.setGstRatePercent(new BigDecimal("3.00"));
        item2.setLineTotal(new BigDecimal("1545.00"));
        order.addItem(item2);

        return order;
    }

    @Test
    @Transactional
    void savesAndFindsOrderWithItemsByUserId() {
        Order saved = orders.save(buildOrder(userId));

        // Force a real DB round-trip: flush pending inserts, then clear the L1
        // cache so findByIdAndUserId rehydrates from an actual SELECT instead of
        // returning the identical in-memory instance.
        entityManager.flush();
        entityManager.clear();

        Optional<Order> found = orders.findByIdAndUserId(saved.getId(), userId);
        assertThat(found).isPresent();
        Order order = found.get();
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COD_CONFIRMED);
        assertThat(order.getPaymentMode()).isEqualTo(PaymentMode.COD);
        assertThat(order.getTotal()).isEqualByComparingTo("3140.00");
        assertThat(order.getShipCity()).isEqualTo("Mumbai");
        assertThat(order.getItems().get(0).getVariant().getId()).isEqualTo(variant.getId());
        assertThat(order.getItems().get(0).getOrder().getId()).isEqualTo(order.getId());
    }

    @Test
    void findByUserIdOrderByIdDescReturnsNewestFirst() {
        Order first = orders.save(buildOrder(userId));
        Order second = orders.save(buildOrder(userId));

        List<Order> result = orders.findByUserIdOrderByIdDesc(userId);

        assertThat(result).extracting(Order::getId)
                .containsExactly(second.getId(), first.getId());
        assertThat(result.get(0).getCreatedAt()).isNotNull();
    }

    @Test
    void findByIdAndUserIdIsEmptyForWrongUser() {
        Order saved = orders.save(buildOrder(userId));

        Optional<Order> found = orders.findByIdAndUserId(saved.getId(), otherUserId);

        assertThat(found).isEmpty();
    }
}
