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
import com.avnagems.api.coupon.CouponApplication;
import com.avnagems.api.coupon.CouponService;
import com.avnagems.api.notification.WhatsAppNotificationService;
import com.avnagems.api.order.OrderPricingService.PricedLine;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.order.dto.AdminOrderDetailDto;
import com.avnagems.api.order.dto.AdminOrderSummaryDto;
import com.avnagems.api.order.dto.BuyNowRequest;
import com.avnagems.api.order.dto.CheckoutQuoteDto;
import com.avnagems.api.order.dto.GuestCheckoutDtos;
import com.avnagems.api.order.dto.OrderCreateResult;
import com.avnagems.api.order.dto.OrderDto;
import com.avnagems.api.order.dto.OrderItemDto;
import com.avnagems.api.order.dto.OrderSummaryDto;
import com.avnagems.api.order.dto.PlaceOrderRequest;
import com.avnagems.api.payment.Payment;
import com.avnagems.api.payment.PaymentRepository;
import com.avnagems.api.payment.PaymentService;
import com.avnagems.api.payment.PaymentStatus;
import com.avnagems.api.payment.RazorpayClient;
import com.avnagems.api.payment.RazorpayRefund;
import com.avnagems.api.payment.dto.PaymentInitResponse;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private static final String CART_EMPTY = "CART_EMPTY";
    private static final String COD_NOT_AVAILABLE = "COD_NOT_AVAILABLE";
    private static final String OUT_OF_STOCK = "OUT_OF_STOCK";
    private static final String ORDER_NOT_FOUND = "ORDER_NOT_FOUND";
    private static final String VARIANT_NOT_FOUND = "VARIANT_NOT_FOUND";
    private static final String INVALID_QTY = "INVALID_QTY";
    private static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";
    private static final String TRACKING_INVALID = "TRACKING_INVALID";
    private static final String REFUND_NOT_ALLOWED = "REFUND_NOT_ALLOWED";

    private static final int TRACKING_MAX_LENGTH = 120;
    private static final int DEFAULT_ADMIN_PAGE_SIZE = 20;
    private static final int MAX_ADMIN_PAGE_SIZE = 100;

    private final CartService cartService;
    private final AddressService addressService;
    private final OrderPricingService pricingService;
    private final PricingProperties pricingProperties;
    private final VariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final EntityManager entityManager;
    private final CouponService couponService;
    private final PaymentService paymentService;
    private final OrderStateMachine stateMachine;
    private final PaymentRepository paymentRepository;
    private final RazorpayClient razorpayClient;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final UserRepository userRepository;
    private WhatsAppNotificationService whatsAppNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWhatsAppNotificationService(WhatsAppNotificationService whatsAppNotificationService) {
        this.whatsAppNotificationService = whatsAppNotificationService;
    }

    public OrderService(
            CartService cartService,
            AddressService addressService,
            OrderPricingService pricingService,
            PricingProperties pricingProperties,
            VariantRepository variantRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            EntityManager entityManager,
            CouponService couponService,
            PaymentService paymentService,
            OrderStateMachine stateMachine,
            PaymentRepository paymentRepository,
            RazorpayClient razorpayClient,
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            UserRepository userRepository) {
        this.cartService = cartService;
        this.addressService = addressService;
        this.pricingService = pricingService;
        this.pricingProperties = pricingProperties;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.entityManager = entityManager;
        this.couponService = couponService;
        this.paymentService = paymentService;
        this.stateMachine = stateMachine;
        this.paymentRepository = paymentRepository;
        this.razorpayClient = razorpayClient;
        this.jdbc = jdbc;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public CheckoutQuoteDto quoteGuest(GuestCheckoutDtos.QuoteRequest req) {
        List<LineToPlace> resolved = resolveActiveVariants(req.items());
        List<PricedLine> lines = resolved.stream()
                .map(l -> new PricedLine(
                        l.variant().getSellingPrice(),
                        l.qty(),
                        l.variant().getProduct().getTaxCategory()))
                .toList();
        CouponApplication coupon = evaluateCoupon(null, null, req.couponCode(), lines, false);
        PriceBreakdown breakdown = pricingService.quote(lines, req.paymentMode(), coupon);
        List<CartItemDto> items = resolved.stream().map(OrderService::toGuestCartItemDto).toList();
        return new CheckoutQuoteDto(items, breakdown);
    }

    /**
     * Places a guest order (userId = null) reusing the exact same server-side
     * pricing, COD cap, atomic stock decrement, and coupon redemption core.
     * Returns a one-time 256-bit guestToken (only its SHA-256 hash is stored).
     */
    public GuestCheckoutDtos.OrderCreateResult placeGuestOrder(GuestCheckoutDtos.PlaceOrderRequest req) {
        String rawToken = GuestTokenUtil.generateToken();
        String tokenHash = GuestTokenUtil.hashToken(rawToken);
        String normalizedEmail = req.email().trim().toLowerCase(java.util.Locale.ROOT);
        Placement placed = transactionTemplate.execute(status -> {
            List<LineToPlace> lines = resolveActiveVariants(req.items());
            GuestCheckoutDtos.AddressInput addr = req.address();
            ShipSnapshot ship = new ShipSnapshot(
                    addr.name().trim(),
                    addr.line1().trim(),
                    addr.line2() == null || addr.line2().isBlank() ? null : addr.line2().trim(),
                    addr.city().trim(),
                    addr.state().trim(),
                    addr.pincode().trim(),
                    addr.phone().trim());
            return persistPlacement(
                    null,
                    normalizedEmail,
                    tokenHash,
                    ship,
                    req.paymentMode(),
                    lines,
                    req.couponCode(),
                    false);
        });
        PaymentInitResponse init = req.paymentMode() == PaymentMode.ONLINE
                ? paymentService.initForOrder(placed.order())
                : null;
        return new GuestCheckoutDtos.OrderCreateResult(placed.dto(), init, rawToken);
    }

    @Transactional(readOnly = true)
    public OrderDto getGuestOrder(Long orderId, String guestToken) {
        return toDto(loadGuestOrderEntity(orderId, guestToken));
    }

    /** Loads and constant-time-authorizes a guest order; collapses missing/mismatch into 404. */
    @Transactional(readOnly = true)
    public Order loadGuestOrderEntity(Long orderId, String guestToken) {
        Order order = orderRepository.findById(orderId)
                .filter(o -> o.getUserId() == null && GuestTokenUtil.matches(guestToken, o.getGuestTokenHash()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));
        // Touch items so callers rendering PDFs outside the TX have them initialized.
        order.getItems().size();
        return order;
    }

    private List<LineToPlace> resolveActiveVariants(List<GuestCheckoutDtos.ItemInput> items) {
        List<LineToPlace> lines = new ArrayList<>();
        for (GuestCheckoutDtos.ItemInput item : items) {
            if (item.qty() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, INVALID_QTY,
                        "qty must be greater than 0");
            }
            ProductVariant variant = variantRepository.findById(item.variantId())
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND, VARIANT_NOT_FOUND, "Variant not found"));
            if (!variant.getProduct().isActive()) {
                throw new ApiException(HttpStatus.NOT_FOUND, VARIANT_NOT_FOUND, "Variant not found");
            }
            lines.add(new LineToPlace(variant, item.qty()));
        }
        return lines;
    }

    private static CartItemDto toGuestCartItemDto(LineToPlace line) {
        ProductVariant v = line.variant();
        Product p = v.getProduct();
        BigDecimal lineTotal = v.getSellingPrice()
                .multiply(BigDecimal.valueOf(line.qty()))
                .setScale(2, RoundingMode.HALF_UP);
        return new CartItemDto(
                v.getId(),
                p.getName(),
                p.getSlug(),
                v.getLabel(),
                v.getSku(),
                v.getMrp(),
                v.getSellingPrice(),
                line.qty(),
                v.getStockQty(),
                lineTotal,
                v.getStockQty() >= line.qty());
    }

    @Transactional(readOnly = true)
    public CheckoutQuoteDto quote(Long userId, PaymentMode mode, String couponCode) {
        // Read-only: must NOT create a cart. findForPricing returns the existing cart or a
        // transient empty one (no insert). Both priced lines and returned items come from it.
        Cart cart = cartService.findForPricing(userId);
        List<PricedLine> lines = toPricedLines(cart);
        // At most one coupon per quote; evaluated without redeeming (used_count untouched)
        // and without the exhaustion gate — a quote still shows the discount for an
        // exhausted coupon (Requirement 3.10); only placement blocks with COUPON_EXHAUSTED.
        CouponApplication coupon = evaluateCoupon(userId, null, couponCode, lines, false);
        PriceBreakdown breakdown = pricingService.quote(lines, mode, coupon);
        List<CartItemDto> items = CartService.toDto(cart).items();
        return new CheckoutQuoteDto(items, breakdown);
    }

    /**
     * Places an order from the cart in either payment mode (LLD: shared
     * {@code placeOrder} replacing {@code placeCod}).
     *
     * <ul>
     *   <li><b>COD</b> — everything happens in ONE placement transaction:
     *       COD cap guard (422 {@code COD_NOT_AVAILABLE}), guarded per-line
     *       stock decrements (409 {@code OUT_OF_STOCK} rolls all back),
     *       order confirmed as COD_CONFIRMED, and the coupon redeemed via the
     *       atomic guarded update — a zero-row redemption throws
     *       {@code COUPON_EXHAUSTED} (422) rolling back the whole placement
     *       so no order, lines, or stock changes persist (Requirement 3.9).</li>
     *   <li><b>ONLINE</b> — the order is persisted PENDING_PAYMENT
     *       <b>without</b> decrementing stock and <b>without</b> redeeming the
     *       coupon (both happen exactly once at the PAID transition —
     *       {@code PaymentService.confirmPaid}); then, AFTER the placement
     *       transaction commits, {@code PaymentService.initForOrder} creates
     *       the Razorpay order + CREATED payment row in its own transaction.
     *       A {@code PAYMENT_INIT_FAILED} (502) therefore leaves the local
     *       PENDING_PAYMENT order retained and re-payable (design: the
     *       customer can re-initiate payment without rebuilding the cart).</li>
     * </ul>
     *
     * <p>Every persisted money field is computed exclusively from catalog
     * data and server config read inside the placement transaction — client
     * price values are never inputs (Requirement 1.4). At most one coupon
     * code per order (single optional field, Requirement 3.14).</p>
     */
    public OrderCreateResult placeOrder(Long userId, PlaceOrderRequest req) {
        // Placement runs (and commits) in its own transaction via TransactionTemplate so
        // the ONLINE payment init below happens strictly after the order row is durable.
        Placement placed = transactionTemplate.execute(status -> placeInTransaction(userId, req));
        return toCreateResult(placed, req.paymentMode());
    }

    /**
     * Buy-now direct checkout (Requirement 2): a single-variant order priced by the
     * same Pricing_Engine rules as cart checkout — the shared
     * {@link #persistPlacement} core gives it exactly the same COD path (cap guard,
     * guarded stock decrement, coupon redemption, all inside one placement
     * transaction) and ONLINE path (PENDING_PAYMENT without stock movement, payment
     * init after the placement transaction commits) as {@code placeOrder}.
     *
     * <p>The customer's cart is never read, priced, or cleared here — buy-now leaves
     * cart contents untouched whether the request succeeds or fails
     * (Requirement 2.4). All money fields are computed server-side from catalog data
     * and config; the request carries no price inputs (Requirement 2.1).</p>
     */
    public OrderCreateResult placeBuyNow(Long userId, BuyNowRequest req) {
        Placement placed = transactionTemplate.execute(status -> buyNowInTransaction(userId, req));
        return toCreateResult(placed, req.paymentMode());
    }

    /**
     * Post-commit result assembly shared by cart checkout and buy-now. ONLINE: own
     * transaction (nothing active here) — creates the Razorpay order and exactly one
     * CREATED payments row (Requirement 1.7). On PAYMENT_INIT_FAILED the 502
     * propagates while the committed PENDING_PAYMENT order stays retained and
     * re-payable. COD: no payment leg, {@code payment} omitted from the JSON.
     */
    private OrderCreateResult toCreateResult(Placement placed, PaymentMode mode) {
        if (mode == PaymentMode.ONLINE) {
            PaymentInitResponse init = paymentService.initForOrder(placed.order());
            return new OrderCreateResult(placed.dto(), init);
        }
        return new OrderCreateResult(placed.dto(), null);
    }

    /**
     * Buy-now placement transaction body: validates the single line (qty ≥ 1 —
     * service-level guard mirroring the DTO's {@code @Min(1)}; variant must exist and
     * its product must be active, Requirement 2.5) and delegates to the shared
     * placement core. Every rejection here throws before any write, so no order is
     * created and stock is unchanged.
     */
    private Placement buyNowInTransaction(Long userId, BuyNowRequest req) {
        if (req.qty() < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, INVALID_QTY,
                    "qty must be greater than 0");
        }
        // Missing variant and inactive product are indistinguishable to the caller:
        // both reject 404 VARIANT_NOT_FOUND (no order created, Requirement 2.5).
        ProductVariant variant = variantRepository.findById(req.variantId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, VARIANT_NOT_FOUND, "Variant not found"));
        if (!variant.getProduct().isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, VARIANT_NOT_FOUND, "Variant not found");
        }
        return persistPlacement(
                userId,
                null,
                null,
                toShipSnapshot(addressService.get(userId, req.addressId())),
                req.paymentMode(),
                List.of(new LineToPlace(variant, req.qty())),
                req.couponCode(),
                false);
    }

    private Placement placeInTransaction(Long userId, PlaceOrderRequest req) {
        // 1. Load cart, guard empty.
        Cart cart = cartService.getOrCreate(userId);
        if (cart.getItems().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CART_EMPTY, "Your cart is empty");
        }
        List<LineToPlace> lines = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            lines.add(new LineToPlace(item.getVariant(), item.getQty()));
        }

        // 2. Shared placement core: address own-check, pricing, guards, order persist,
        //    coupon redemption, denormalized stock recompute.
        Address address = addressService.get(userId, req.addressId());
        boolean deferCartClear = req.paymentMode() == PaymentMode.ONLINE;
        Placement placed = persistPlacement(
                userId, null, null, toShipSnapshot(address), req.paymentMode(), lines, req.couponCode(), deferCartClear);

        // 3. Clear the cart immediately for COD only (reloaded fresh — persistPlacement
        //    cleared the persistence context). For ONLINE cart checkouts, cart clearing
        //    is deferred until PaymentService.confirmPaid so a failed or abandoned payment
        //    never wipes out the customer's cart. Buy-now never touches the cart.
        if (!deferCartClear) {
            cartService.clear(cartService.getOrCreate(userId));
        }
        return placed;
    }

    private static ShipSnapshot toShipSnapshot(Address address) {
        return new ShipSnapshot(
                address.getName(),
                address.getLine1(),
                address.getLine2(),
                address.getCity(),
                address.getState(),
                address.getPincode(),
                address.getPhone());
    }

    /**
     * Shared placement core for cart checkout, buy-now, and guest checkout. Runs inside
     * the caller's placement transaction: any thrown rejection rolls back every write
     * (order, lines, stock decrements, coupon redemption) atomically.
     */
    private Placement persistPlacement(
            Long userId,
            String guestEmail,
            String guestTokenHash,
            ShipSnapshot ship,
            PaymentMode mode,
            List<LineToPlace> linesToPlace,
            String couponCode,
            boolean clearCartOnPaid) {
        boolean cod = mode == PaymentMode.COD;

        // 2. Price the lines with live variant prices read in THIS transaction; the
        //    optional coupon is evaluated against this exact server-side subtotal.
        List<PricedLine> lines = new ArrayList<>();
        for (LineToPlace line : linesToPlace) {
            lines.add(new PricedLine(
                    line.variant().getSellingPrice(),
                    line.qty(),
                    line.variant().getProduct().getTaxCategory()));
        }
        CouponApplication coupon = evaluateCoupon(userId, guestEmail, couponCode, lines, true);
        PriceBreakdown breakdown = pricingService.quote(lines, mode, coupon);

        if (cod) {
            // 3. Enforce the COD cap (LLD-1 guard surfaced on the breakdown).
            if (!breakdown.codAllowed()) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, COD_NOT_AVAILABLE,
                        "Cash on delivery is not available for this order value");
            }

            // 4. Atomic stock guard per line (rolls back all prior decrements on failure).
            //    ONLINE never decrements here — stock moves at the PAID transition.
            for (LineToPlace line : linesToPlace) {
                int updated = variantRepository.decrementStock(line.variant().getId(), line.qty());
                if (updated == 0) {
                    throw new ApiException(HttpStatus.CONFLICT, OUT_OF_STOCK,
                            line.variant().getProduct().getName() + " is out of stock");
                }
            }
        }

        // 5. Build + save the order with snapshotted lines.
        Order order = new Order();
        order.setUserId(userId);
        order.setGuestEmail(guestEmail);
        order.setGuestTokenHash(guestTokenHash);
        order.setStatus(cod ? OrderStatus.COD_CONFIRMED : OrderStatus.PENDING_PAYMENT);
        order.setPaymentMode(mode);
        order.setSubtotal(breakdown.subtotal());
        order.setGstAmount(breakdown.gstAmount());
        order.setCodFee(breakdown.codFee());
        order.setPrepaidDiscount(breakdown.prepaidDiscount());
        order.setCouponDiscount(breakdown.couponDiscount());
        if (coupon != null) {
            // Lock the coupon on the order (V5 columns): id, normalized code, discount.
            order.setCouponId(coupon.coupon().getId());
            order.setCouponCode(coupon.coupon().getCode());
        }
        order.setTotal(breakdown.total());
        order.setClearCartOnPaid(clearCartOnPaid);
        order.setShipName(ship.name());
        order.setShipLine1(ship.line1());
        order.setShipLine2(ship.line2());
        order.setShipCity(ship.city());
        order.setShipState(ship.state());
        order.setShipPincode(ship.pincode());
        order.setShipPhone(ship.phone());

        Set<Long> affectedProductIds = new LinkedHashSet<>();
        for (LineToPlace line : linesToPlace) {
            ProductVariant variant = line.variant();
            Product product = variant.getProduct();
            affectedProductIds.add(product.getId());

            String taxCategory = product.getTaxCategory();
            BigDecimal unitSellingPrice = variant.getSellingPrice();
            BigDecimal lineTotal = unitSellingPrice
                    .multiply(BigDecimal.valueOf(line.qty()))
                    .setScale(2, RoundingMode.HALF_UP);

            OrderItem orderItem = new OrderItem();
            orderItem.setVariant(variant);
            orderItem.setProductName(product.getName());
            orderItem.setVariantLabel(variant.getLabel());
            orderItem.setSku(variant.getSku());
            orderItem.setQty(line.qty());
            orderItem.setUnitMrp(variant.getMrp());
            orderItem.setUnitSellingPrice(unitSellingPrice);
            orderItem.setGstRatePercent(pricingProperties.getGst().rateFor(taxCategory));
            orderItem.setLineTotal(lineTotal);
            order.addItem(orderItem);
        }
        Order saved = orderRepository.save(order);

        // 6. COD coupon redemption INSIDE the placement transaction: the guarded
        //    used_count increment throws COUPON_EXHAUSTED (422) on a zero-row match,
        //    rolling back the order, lines, and stock decrements atomically.
        //    ONLINE redemption happens at the PAID transition (PaymentService.confirmPaid).
        if (cod && coupon != null) {
            couponService.redeem(coupon.coupon());
        }

        // The bulk stock decrement bypassed the persistence context. Flush the order
        // insert, then clear so the reloaded products below see the decremented stock
        // (and Hibernate doesn't overwrite it with stale managed variants).
        entityManager.flush();
        entityManager.clear();

        // 7. Recompute denormalized stock on each affected product from fresh state
        //    (COD only — ONLINE placement never touched stock).
        if (cod) {
            for (Long productId : affectedProductIds) {
                Product product = productRepository.findById(productId).orElseThrow();
                product.recomputeDenormalized();
                productRepository.save(product);
            }
        }

        // 8. Return the persisted order (createdAt now populated by the DB default);
        //    the DTO is built here, inside the transaction, while items are loadable.
        Order reloaded = orderRepository.findById(saved.getId()).orElseThrow();
        if (cod && whatsAppNotificationService != null) {
            whatsAppNotificationService.sendOrderConfirmation(reloaded);
        }
        return new Placement(reloaded, toDto(reloaded));
    }

    /**
     * Evaluates the optional single coupon code against the server-side subtotal of
     * {@code lines} (same per-line rounding as the pricing engine). Null/blank code →
     * no coupon; validation and applicability errors propagate from the
     * {@code CouponService} evaluation (never mutates {@code used_count}).
     *
     * @param forPlacement {@code true} for the placement path (the exhaustion gate is
     *                     enforced), {@code false} for the quote path (Requirement 3.10:
     *                     the discount is still computed for an exhausted coupon)
     */
    private CouponApplication evaluateCoupon(
            Long userId, String guestEmail, String couponCode, List<PricedLine> lines, boolean forPlacement) {
        if (couponCode == null || couponCode.isBlank()) {
            return null;
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        for (PricedLine line : lines) {
            subtotal = subtotal.add(line.unitSellingPrice()
                    .multiply(BigDecimal.valueOf(line.qty()))
                    .setScale(2, RoundingMode.HALF_UP));
        }
        BigDecimal normalizedSubtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        CouponApplication app = forPlacement
                ? couponService.evaluate(couponCode, normalizedSubtotal)
                : couponService.evaluateForQuote(couponCode, normalizedSubtotal);
        Integer perUserLimit = app.coupon().getPerUserLimit();
        if (perUserLimit != null) {
            long used = userId != null
                    ? orderRepository.countCouponUsesByUser(userId, app.coupon().getId())
                    : (guestEmail != null && !guestEmail.isBlank()
                            ? orderRepository.countCouponUsesByGuestEmail(guestEmail, app.coupon().getId())
                            : 0L);
            if (used >= perUserLimit) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "COUPON_USER_LIMIT_REACHED",
                        "You have already used this coupon the maximum number of times");
            }
        }
        return app;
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

    /**
     * Admin order list, optionally filtered by status and/or payment mode
     * (either filter may be omitted). Page size defaults to 20 and is capped
     * at 100, newest first.
     */
    @Transactional(readOnly = true)
    public Page<AdminOrderSummaryDto> adminList(OrderStatus status, PaymentMode mode, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampAdminPageSize(size),
                Sort.by(Sort.Direction.DESC, "id"));
        return orderRepository.findForAdmin(status, mode, pageable).map(this::toAdminSummary);
    }

    /** Admin order detail, including tracking info and the legal next transitions. */
    @Transactional(readOnly = true)
    public AdminOrderDetailDto adminGet(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));
        return toAdminDetail(order);
    }

    /**
     * Admin-initiated refund. Delegates entirely to
     * {@link PaymentService#refund} for eligibility checks and the Razorpay
     * refund call; this method only re-throws the same {@code ORDER_NOT_FOUND}
     * 404 the other admin endpoints use when the order id is unknown.
     */
    @Transactional
    public void adminRefund(Long orderId, BigDecimal amount, String reason) {
        if (!orderRepository.existsById(orderId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found");
        }
        paymentService.refund(orderId, amount, reason);
    }

    private static int clampAdminPageSize(int size) {
        if (size <= 0) return DEFAULT_ADMIN_PAGE_SIZE;
        return Math.min(size, MAX_ADMIN_PAGE_SIZE);
    }

    private String emailFor(Order order) {
        if (order.getUserId() == null) {
            return order.getGuestEmail();
        }
        return userRepository.findById(order.getUserId()).map(User::getEmail).orElse(null);
    }

    private AdminOrderSummaryDto toAdminSummary(Order order) {
        return new AdminOrderSummaryDto(
                order.getId(),
                order.getStatus().name(),
                order.getPaymentMode().name(),
                order.getTotal(),
                order.getItems().size(),
                emailFor(order),
                order.getCreatedAt());
    }

    private AdminOrderDetailDto toAdminDetail(Order order) {
        OrderDto dto = toDto(order);
        return new AdminOrderDetailDto(
                dto.id(),
                dto.status(),
                dto.paymentMode(),
                dto.subtotal(),
                dto.couponDiscount(),
                dto.gstAmount(),
                dto.codFee(),
                dto.prepaidDiscount(),
                dto.total(),
                dto.shipTo(),
                dto.items(),
                emailFor(order),
                order.getTrackingRef(),
                order.getCourier(),
                order.isNeedsManualReview(),
                order.getNeedsManualReviewReason(),
                dto.createdAt(),
                stateMachine.nextTransitions(order.getStatus()));
    }

    // ------------------------------------------------------------------
    // Admin transition orchestration (task 11.1) — every admin-driven
    // status change goes through here: OrderStateMachine legality check,
    // a status-guarded UPDATE for concurrency, and per-transition side
    // effects (stock restore, refund initiation, audit timestamps)
    // applied at most once. (Requirements 9.2–9.8, 9.10, 9.11, 9.12)
    // ------------------------------------------------------------------

    /**
     * Applies an admin-requested status transition with exactly-once side
     * effects.
     *
     * <p><b>Concurrency (Requirement 9.12)</b> — beyond
     * {@link OrderStateMachine#assertTransition}, the actual status change is
     * a status-guarded UPDATE ({@code WHERE status = :from}). Between two
     * concurrent requests the database row lock serializes the updates: the
     * loser's guarded UPDATE matches zero rows and throws
     * {@code INVALID_STATUS_TRANSITION} (422), rolling back everything it
     * did. Side effects run only after the guarded UPDATE wins, so stock
     * restoration, refund initiation, and audit timestamps apply at most
     * once.</p>
     *
     * <p><b>Refund ordering (Requirement 9.11)</b> — refund-triggering
     * cancellations initiate the Razorpay refund <i>inside</i> this
     * transactional method; a {@code REFUND_INIT_FAILED} (502) from the
     * client's exhausted retries propagates as an {@link ApiException} and
     * rolls back the whole transaction, leaving order status, audit columns,
     * and stock unchanged. The two cancel paths order the refund differently
     * only because {@code PaymentService.refund} guards on the order being
     * PAID/DELIVERED (Requirement 1.21):</p>
     * <ul>
     *   <li><b>PAID → CANCELLED</b> — a guarded "claim" UPDATE (stamps
     *       {@code cancelled_at}, status untouched) wins the concurrency race
     *       first, then {@link PaymentService#refund} runs while the order is
     *       still PAID, then the status flips to CANCELLED. All three commit
     *       or roll back atomically.</li>
     *   <li><b>FULFILLED (ONLINE) → CANCELLED</b> — {@code PaymentService.refund}
     *       rejects FULFILLED orders, so the refund is initiated directly
     *       against the Razorpay boundary ({@link #initiateCancellationRefund})
     *       AFTER the guarded UPDATE wins — the mandate comes from
     *       Requirement 9.5, not the admin refund endpoint that
     *       Requirement 1.21 governs.</li>
     * </ul>
     *
     * <p><b>REFUNDED target (design refund flow)</b> — a transition request
     * to REFUNDED does NOT change the order status here. It delegates to
     * {@link PaymentService#refund} (202-style semantics): the refund intent
     * is recorded on the payment row and the order transitions to REFUNDED —
     * stamping {@code refunded_at} — only when the {@code refund.processed}
     * webhook or the reconciliation poll invokes
     * {@code PaymentService.markRefunded}. For a PAID order the stock of
     * every line is restored here, exactly once (Requirement 9.5) — a repeat
     * request is stopped by the payment no longer being CAPTURED
     * ({@code REFUND_NOT_ALLOWED} 409) before reaching the stock restore.</p>
     *
     * <p>System-driven statuses (PAID, PAYMENT_FAILED, EXPIRED) are never
     * reachable through this method — they belong to the webhook /
     * reconciliation / expiry paths which carry their own side effects.</p>
     *
     * @param orderId the order to transition
     * @param target  the requested target status
     * @param args    transition inputs; {@code trackingRef}/{@code courier}
     *                are required for SHIPPED and ignored otherwise
     * @return the order DTO reloaded after the transition (for the REFUNDED
     *         delegation, the order still in its pre-refund status)
     */
    @Transactional
    public OrderDto transition(Long orderId, OrderStatus target, TransitionArgs args) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));
        OrderStatus from = order.getStatus();

        assertAdminDriven(target);
        stateMachine.assertTransition(from, target);

        // FULFILLED → SHIPPED input validation happens BEFORE any write so a
        // violation leaves status, tracking_ref, and courier unchanged
        // (Requirements 9.3, 9.10).
        String trackingRef = null;
        String courier = null;
        if (target == OrderStatus.SHIPPED) {
            trackingRef = requireTrackingField(
                    args == null ? null : args.trackingRef(), "trackingRef");
            courier = requireTrackingField(
                    args == null ? null : args.courier(), "courier");
        }

        boolean online = order.getPaymentMode() == PaymentMode.ONLINE;
        // Snapshot the stock movements up front — after the guarded JDBC
        // updates below the persistence context gets cleared.
        List<StockRestoreLine> lines = snapshotStockLines(order);

        if (target == OrderStatus.REFUNDED) {
            return refundWithoutStatusChange(orderId, from, lines);
        }

        if (from == OrderStatus.PAID && target == OrderStatus.CANCELLED) {
            cancelPaidOrder(orderId);
        } else {
            int updated = applyGuardedStatusUpdate(orderId, from, target, trackingRef, courier);
            if (updated == 0) {
                // Concurrent loser: another request changed the status first.
                throw invalidTransition(from, target);
            }
            if (from == OrderStatus.FULFILLED && target == OrderStatus.CANCELLED && online) {
                // Refund AFTER the guarded UPDATE won → initiated at most
                // once; a 502 here rolls the status change back (Req 9.11).
                initiateCancellationRefund(orderId);
            }
        }

        if (restoresStock(from, target, online)) {
            restoreStockOnce(orderId, lines);
        }

        // The guarded UPDATEs bypassed the persistence context: flush pending
        // JPA changes (e.g. the payment row's refund intent), then clear so
        // the reload below sees the post-transition row.
        entityManager.flush();
        entityManager.clear();
        Order reloaded = orderRepository.findById(orderId).orElseThrow();
        return toDto(reloaded);
    }

    /**
     * PAID, PAYMENT_FAILED, and EXPIRED are system-driven targets (webhook /
     * reconciliation poll / expiry scheduler) with their own exactly-once
     * side-effect gates; admitting them here would apply a bare status change
     * without those effects. They are rejected exactly like an illegal pair.
     */
    private static void assertAdminDriven(OrderStatus target) {
        if (target == OrderStatus.PAID
                || target == OrderStatus.PAYMENT_FAILED
                || target == OrderStatus.EXPIRED) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, INVALID_STATUS_TRANSITION,
                    "Transition to " + target + " is system-driven and cannot be requested");
        }
    }

    /** Requirement 9.3/9.10: non-blank, at most 120 characters, trimmed. */
    private static String requireTrackingField(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TRACKING_INVALID,
                    field + " is required for the SHIPPED transition");
        }
        if (trimmed.length() > TRACKING_MAX_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TRACKING_INVALID,
                    field + " must be at most " + TRACKING_MAX_LENGTH + " characters");
        }
        return trimmed;
    }

    /**
     * The status-guarded UPDATE for every transition except PAID → CANCELLED
     * (which needs the claim/refund/flip split — see {@link #cancelPaidOrder}).
     * Audit timestamps are stamped in the same statement as the status change
     * so they exist iff the transition applied (Requirement 9.8).
     */
    private int applyGuardedStatusUpdate(
            Long orderId, OrderStatus from, OrderStatus target,
            String trackingRef, String courier) {
        return switch (target) {
            case SHIPPED -> jdbc.update("""
                    UPDATE orders SET status = 'SHIPPED', tracking_ref = ?, courier = ?
                    WHERE id = ? AND status = ?""",
                    trackingRef, courier, orderId, from.name());
            case CANCELLED -> jdbc.update("""
                    UPDATE orders SET status = 'CANCELLED', cancelled_at = now()
                    WHERE id = ? AND status = ?""",
                    orderId, from.name());
            case RTO_RETURNED -> jdbc.update("""
                    UPDATE orders SET status = 'RTO_RETURNED', rto_at = now()
                    WHERE id = ? AND status = ?""",
                    orderId, from.name());
            case COD_SETTLED -> jdbc.update("""
                    UPDATE orders SET status = 'COD_SETTLED', cod_settled_at = now()
                    WHERE id = ? AND status = ?""",
                    orderId, from.name());
            case FULFILLED, DELIVERED -> jdbc.update(
                    "UPDATE orders SET status = ? WHERE id = ? AND status = ?",
                    target.name(), orderId, from.name());
            // assertAdminDriven + assertTransition make anything else unreachable.
            default -> throw new IllegalStateException("Unexpected admin target " + target);
        };
    }

    /**
     * PAID → CANCELLED with the refund initiated through
     * {@link PaymentService#refund} (Requirement 9.5), split in three so the
     * refund runs while the order is still PAID (its PAID/DELIVERED guard,
     * Requirement 1.21) yet still strictly after this request won the
     * concurrency race:
     * <ol>
     *   <li><b>Claim</b> — guarded UPDATE stamping {@code cancelled_at} only.
     *       A concurrent request blocks on the row lock and re-evaluates to
     *       zero rows after the winner commits → 422, without ever calling
     *       Razorpay.</li>
     *   <li><b>Refund</b> — {@code PaymentService.refund} (full amount);
     *       {@code REFUND_INIT_FAILED} (502) or {@code REFUND_NOT_ALLOWED}
     *       (409) rolls the claim back, leaving the order untouched
     *       (Requirement 9.11).</li>
     *   <li><b>Flip</b> — the guarded status change to CANCELLED.</li>
     * </ol>
     * All three statements commit or roll back as one transaction.
     */
    private void cancelPaidOrder(Long orderId) {
        int claimed = jdbc.update("""
                UPDATE orders SET cancelled_at = now()
                WHERE id = ? AND status = 'PAID' AND cancelled_at IS NULL""", orderId);
        if (claimed == 0) {
            throw invalidTransition(OrderStatus.PAID, OrderStatus.CANCELLED);
        }
        paymentService.refund(orderId, null, "Admin cancellation of PAID order " + orderId);
        int updated = jdbc.update("""
                UPDATE orders SET status = 'CANCELLED'
                WHERE id = ? AND status = 'PAID'""", orderId);
        if (updated == 0) {
            throw invalidTransition(OrderStatus.PAID, OrderStatus.CANCELLED);
        }
    }

    /**
     * Admin transition request to REFUNDED (design refund flow): initiate the
     * refund and let {@code PaymentService.markRefunded} complete the actual
     * PAID/DELIVERED → REFUNDED transition asynchronously when the
     * {@code refund.processed} webhook or the reconciliation poll reports it
     * (that path stamps {@code refunded_at}, Requirement 9.8). For a PAID
     * order the stock is restored here exactly once (Requirement 9.5): a
     * second request fails inside {@code refund()} — the payment is no longer
     * CAPTURED — before reaching the restore, and a 502 rolls everything back.
     * DELIVERED → REFUNDED restores nothing (the goods are with the customer).
     */
    private OrderDto refundWithoutStatusChange(
            Long orderId, OrderStatus from, List<StockRestoreLine> lines) {
        paymentService.refund(orderId, null,
                "Admin-requested refund via status transition for order " + orderId);
        if (from == OrderStatus.PAID) {
            restoreStockOnce(orderId, lines);
        }
        entityManager.flush();
        entityManager.clear();
        return toDto(orderRepository.findById(orderId).orElseThrow());
    }

    /**
     * Refund initiation for FULFILLED (ONLINE) → CANCELLED, mandated by
     * Requirement 9.5. {@code PaymentService.refund} cannot serve this path —
     * its PAID/DELIVERED order-status guard implements Requirement 1.21 for
     * the admin refund endpoint — so the same createRefund + refund-intent
     * recording runs here directly. Called strictly AFTER the guarded status
     * UPDATE won, so it executes at most once; a {@code REFUND_INIT_FAILED}
     * (502) from the client's exhausted retries rolls back the status change
     * and any stock movement with it (Requirement 9.11). The payment row is
     * marked REFUND_PENDING with the refund id so the {@code refund.processed}
     * webhook and the pending-refund reconciliation poll can track it.
     */
    private void initiateCancellationRefund(Long orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .filter(p -> p.getStatus() == PaymentStatus.CAPTURED
                        && p.getRazorpayPaymentId() != null
                        && !p.getRazorpayPaymentId().isBlank())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, REFUND_NOT_ALLOWED,
                        "Order has no captured payment to refund"));

        // v1 refunds the full captured amount (null = full to Razorpay).
        // Retry + REFUND_INIT_FAILED (502) on exhaustion happen inside the client.
        BigDecimal refundable = payment.getAmount();
        RazorpayRefund refund = razorpayClient.createRefund(payment.getRazorpayPaymentId(), null);

        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setRazorpayRefundId(refund.id());
        payment.setRefundAmount(refundable);
        payment.setUpdatedAt(Instant.now());
        paymentRepository.save(payment);

        log.info("refund {} initiated for cancelled order {} (amount {})",
                refund.id(), orderId, refundable);
    }

    /**
     * Which transitions restore stock (design transition rules table):
     * every pre-ship cancellation (COD_CONFIRMED/PAID/FULFILLED → CANCELLED)
     * and the COD return path SHIPPED → RTO_RETURNED. An ONLINE RTO keeps its
     * timestamp but moves no stock (the table scopes RTO restore to COD).
     */
    private static boolean restoresStock(OrderStatus from, OrderStatus target, boolean online) {
        if (target == OrderStatus.CANCELLED) {
            return from == OrderStatus.COD_CONFIRMED
                    || from == OrderStatus.PAID
                    || from == OrderStatus.FULFILLED;
        }
        return target == OrderStatus.RTO_RETURNED && from == OrderStatus.SHIPPED && !online;
    }

    /** Snapshot of one line's stock movement, taken before the persistence context is cleared. */
    private record StockRestoreLine(long variantId, int qty, long productId) {
    }

    private static List<StockRestoreLine> snapshotStockLines(Order order) {
        List<StockRestoreLine> lines = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            lines.add(new StockRestoreLine(
                    item.getVariant().getId(),
                    item.getQty(),
                    item.getVariant().getProduct().getId()));
        }
        return lines;
    }

    /**
     * Restores {@code stock_qty} for every order line (a plain increment
     * needs no guard — it cannot go negative) and recomputes the denormalized
     * product read fields, mirroring {@code persistPlacement}. Runs only
     * after the caller's guarded UPDATE (or the refund initiation gate for
     * the REFUNDED delegation) won, so it applies at most once per order
     * (Requirements 9.4, 9.5, 9.6, 9.12).
     */
    private void restoreStockOnce(Long orderId, List<StockRestoreLine> lines) {
        Set<Long> affectedProductIds = new LinkedHashSet<>();
        for (StockRestoreLine line : lines) {
            jdbc.update("UPDATE product_variants SET stock_qty = stock_qty + ? WHERE id = ?",
                    line.qty(), line.variantId());
            affectedProductIds.add(line.productId());
        }
        log.info("stock restored for {} line(s) of order {}", lines.size(), orderId);

        // The raw updates bypassed the persistence context: flush pending JPA
        // writes first (never lose them), then clear so the reloaded products
        // see the incremented stock.
        entityManager.flush();
        entityManager.clear();
        for (Long productId : affectedProductIds) {
            Product product = productRepository.findById(productId).orElseThrow();
            product.recomputeDenormalized();
            productRepository.save(product);
        }
    }

    private static ApiException invalidTransition(OrderStatus from, OrderStatus target) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, INVALID_STATUS_TRANSITION,
                "Cannot transition order from " + from + " to " + target);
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
                order.getCouponCode(),
                order.getCouponDiscount(),
                order.getGstAmount(),
                order.getCodFee(),
                order.getPrepaidDiscount(),
                order.getTotal(),
                shipTo,
                items,
                order.getCreatedAt());
    }

    /** Committed placement result: the persisted order plus its DTO built in-transaction. */
    private record Placement(Order order, OrderDto dto) {
    }

    /**
     * A line to place: a managed variant (loaded in the placement transaction, so its
     * selling price is live) plus the ordered quantity. Source-agnostic — built from
     * cart items (cart checkout) or a single variant lookup (buy-now).
     */
    private record ShipSnapshot(
            String name, String line1, String line2, String city, String state, String pincode, String phone) {
    }

    private record LineToPlace(ProductVariant variant, int qty) {
    }
}
