package com.avnagems.api.order;

import com.avnagems.api.account.Address;
import com.avnagems.api.account.AddressService;
import com.avnagems.api.cart.Cart;
import com.avnagems.api.cart.CartItem;
import com.avnagems.api.cart.CartService;
import com.avnagems.api.cart.VariantRepository;
import com.avnagems.api.cart.dto.CartItemDto;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
import com.avnagems.api.catalog.ProductVariant;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.order.OrderPricingService.PricedLine;
import com.avnagems.api.order.dto.CheckoutQuoteDto;
import com.avnagems.api.order.dto.OrderDto;
import com.avnagems.api.order.dto.OrderItemDto;
import com.avnagems.api.order.dto.OrderSummaryDto;
import com.avnagems.api.order.dto.PlaceOrderRequest;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private static final String CART_EMPTY = "CART_EMPTY";
    private static final String ONLINE_NOT_AVAILABLE = "ONLINE_NOT_AVAILABLE";
    private static final String COD_NOT_ALLOWED = "COD_NOT_ALLOWED";
    private static final String OUT_OF_STOCK = "OUT_OF_STOCK";
    private static final String ORDER_NOT_FOUND = "ORDER_NOT_FOUND";

    private final CartService cartService;
    private final AddressService addressService;
    private final OrderPricingService pricingService;
    private final PricingProperties pricingProperties;
    private final VariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final EntityManager entityManager;

    public OrderService(
            CartService cartService,
            AddressService addressService,
            OrderPricingService pricingService,
            PricingProperties pricingProperties,
            VariantRepository variantRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            EntityManager entityManager) {
        this.cartService = cartService;
        this.addressService = addressService;
        this.pricingService = pricingService;
        this.pricingProperties = pricingProperties;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public CheckoutQuoteDto quote(Long userId, PaymentMode mode) {
        // Read-only: must NOT create a cart. findForPricing returns the existing cart or a
        // transient empty one (no insert). Both priced lines and returned items come from it.
        Cart cart = cartService.findForPricing(userId);
        PriceBreakdown breakdown = pricingService.quote(toPricedLines(cart), mode);
        List<CartItemDto> items = CartService.toDto(cart).items();
        return new CheckoutQuoteDto(items, breakdown);
    }

    @Transactional
    public OrderDto placeCod(Long userId, PlaceOrderRequest req) {
        // 1. Load cart, guard empty.
        Cart cart = cartService.getOrCreate(userId);
        if (cart.getItems().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CART_EMPTY, "Your cart is empty");
        }

        // 2. Load + own-check the address.
        Address address = addressService.get(userId, req.addressId());

        // 3. Reject online payment (Phase 4).
        if (req.paymentMode() != PaymentMode.COD) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ONLINE_NOT_AVAILABLE,
                    "Online payment is not available yet");
        }

        // 4. Price the cart with live variant prices.
        List<PricedLine> lines = toPricedLines(cart);
        PriceBreakdown breakdown = pricingService.quote(lines, PaymentMode.COD);

        // 5. Enforce COD cap.
        if (!breakdown.codAllowed()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, COD_NOT_ALLOWED,
                    "Cash on delivery is not available for this order value");
        }

        // 6. Atomic stock guard per line (rolls back all prior decrements on failure).
        for (CartItem item : cart.getItems()) {
            ProductVariant variant = item.getVariant();
            int updated = variantRepository.decrementStock(variant.getId(), item.getQty());
            if (updated == 0) {
                throw new ApiException(HttpStatus.CONFLICT, OUT_OF_STOCK,
                        variant.getProduct().getName() + " is out of stock");
            }
        }

        // 7. Build + save the order with snapshotted lines.
        Order order = new Order();
        order.setUserId(userId);
        order.setStatus(OrderStatus.COD_CONFIRMED);
        order.setPaymentMode(PaymentMode.COD);
        order.setSubtotal(breakdown.subtotal());
        order.setGstAmount(breakdown.gstAmount());
        order.setCodFee(breakdown.codFee());
        order.setPrepaidDiscount(breakdown.prepaidDiscount());
        order.setTotal(breakdown.total());
        order.setShipName(address.getName());
        order.setShipLine1(address.getLine1());
        order.setShipLine2(address.getLine2());
        order.setShipCity(address.getCity());
        order.setShipState(address.getState());
        order.setShipPincode(address.getPincode());
        order.setShipPhone(address.getPhone());

        Set<Long> affectedProductIds = new LinkedHashSet<>();
        for (CartItem item : cart.getItems()) {
            ProductVariant variant = item.getVariant();
            Product product = variant.getProduct();
            affectedProductIds.add(product.getId());

            String taxCategory = product.getTaxCategory();
            BigDecimal unitSellingPrice = variant.getSellingPrice();
            BigDecimal lineTotal = unitSellingPrice
                    .multiply(BigDecimal.valueOf(item.getQty()))
                    .setScale(2, RoundingMode.HALF_UP);

            OrderItem orderItem = new OrderItem();
            orderItem.setVariant(variant);
            orderItem.setProductName(product.getName());
            orderItem.setVariantLabel(variant.getLabel());
            orderItem.setSku(variant.getSku());
            orderItem.setQty(item.getQty());
            orderItem.setUnitMrp(variant.getMrp());
            orderItem.setUnitSellingPrice(unitSellingPrice);
            orderItem.setGstRatePercent(pricingProperties.getGst().rateFor(taxCategory));
            orderItem.setLineTotal(lineTotal);
            order.addItem(orderItem);
        }
        Order saved = orderRepository.save(order);

        // The bulk stock decrement bypassed the persistence context. Flush the order
        // insert, then clear so the reloaded products below see the decremented stock
        // (and Hibernate doesn't overwrite it with stale managed variants).
        entityManager.flush();
        entityManager.clear();

        // 8. Recompute denormalized stock on each affected product from fresh state.
        for (Long productId : affectedProductIds) {
            Product product = productRepository.findById(productId).orElseThrow();
            product.recomputeDenormalized();
            productRepository.save(product);
        }

        // 9. Clear the cart (reloaded fresh after the context clear).
        cartService.clear(cartService.getOrCreate(userId));

        // 10. Return the persisted order (createdAt now populated by the DB default).
        return toDto(orderRepository.findById(saved.getId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryDto> list(Long userId) {
        return orderRepository.findByUserIdOrderByIdDesc(userId).stream()
                .map(OrderService::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderDto get(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));
        return toDto(order);
    }

    private static List<PricedLine> toPricedLines(Cart cart) {
        List<PricedLine> lines = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            ProductVariant variant = item.getVariant();
            lines.add(new PricedLine(
                    variant.getSellingPrice(),
                    item.getQty(),
                    variant.getProduct().getTaxCategory()));
        }
        return lines;
    }

    private static OrderSummaryDto toSummary(Order order) {
        int itemCount = order.getItems().stream().mapToInt(OrderItem::getQty).sum();
        return new OrderSummaryDto(
                order.getId(),
                order.getStatus().name(),
                order.getPaymentMode().name(),
                order.getTotal(),
                itemCount,
                order.getCreatedAt());
    }

    private static OrderDto toDto(Order order) {
        List<OrderItemDto> items = order.getItems().stream()
                .map(i -> new OrderItemDto(
                        i.getProductName(),
                        i.getVariantLabel(),
                        i.getSku(),
                        i.getQty(),
                        i.getUnitMrp(),
                        i.getUnitSellingPrice(),
                        i.getLineTotal()))
                .toList();
        OrderDto.ShipTo shipTo = new OrderDto.ShipTo(
                order.getShipName(),
                order.getShipLine1(),
                order.getShipLine2(),
                order.getShipCity(),
                order.getShipState(),
                order.getShipPincode(),
                order.getShipPhone());
        return new OrderDto(
                order.getId(),
                order.getStatus().name(),
                order.getPaymentMode().name(),
                order.getSubtotal(),
                order.getGstAmount(),
                order.getCodFee(),
                order.getPrepaidDiscount(),
                order.getTotal(),
                shipTo,
                items,
                order.getCreatedAt());
    }
}
