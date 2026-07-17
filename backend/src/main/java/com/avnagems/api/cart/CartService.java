package com.avnagems.api.cart;

import com.avnagems.api.cart.dto.AddItemRequest;
import com.avnagems.api.cart.dto.CartDto;
import com.avnagems.api.cart.dto.CartItemDto;
import com.avnagems.api.catalog.ProductVariant;
import com.avnagems.api.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    private static final String VARIANT_NOT_FOUND = "VARIANT_NOT_FOUND";
    private static final String INVALID_QTY = "INVALID_QTY";

    private final CartRepository cartRepository;
    private final VariantRepository variantRepository;

    public CartService(CartRepository cartRepository, VariantRepository variantRepository) {
        this.cartRepository = cartRepository;
        this.variantRepository = variantRepository;
    }

    @Transactional
    public Cart getOrCreate(Long userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setUserId(userId);
            return cartRepository.save(cart);
        });
    }

    @Transactional(readOnly = true)
    public CartDto view(Long userId) {
        Cart cart = cartRepository.findByUserId(userId).orElseGet(Cart::new);
        return toDto(cart);
    }

    /**
     * Returns the user's existing cart, or a transient empty {@link Cart} if none exists.
     * Unlike {@link #getOrCreate(Long)} this performs NO insert, so it is safe to use inside
     * a read-only transaction (e.g. checkout quote).
     */
    @Transactional(readOnly = true)
    public Cart findForPricing(Long userId) {
        return cartRepository.findByUserId(userId).orElseGet(Cart::new);
    }

    @Transactional
    public CartDto addItem(Long userId, AddItemRequest req) {
        if (req.qty() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, INVALID_QTY, "qty must be greater than 0");
        }
        ProductVariant variant = variantRepository.findById(req.variantId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, VARIANT_NOT_FOUND, "Variant not found"));

        Cart cart = getOrCreate(userId);
        CartItem existing = findItem(cart, req.variantId());
        if (existing != null) {
            existing.setQty(existing.getQty() + req.qty());
        } else {
            CartItem item = new CartItem();
            item.setCart(cart);
            item.setVariant(variant);
            item.setQty(req.qty());
            cart.getItems().add(item);
        }
        cartRepository.save(cart);
        return toDto(cart);
    }

    @Transactional
    public CartDto updateItem(Long userId, Long variantId, int qty) {
        Cart cart = getOrCreate(userId);
        CartItem existing = findItem(cart, variantId);
        if (existing != null) {
            if (qty <= 0) {
                cart.getItems().remove(existing);
            } else {
                existing.setQty(qty);
            }
            cartRepository.save(cart);
        }
        return toDto(cart);
    }

    @Transactional
    public CartDto removeItem(Long userId, Long variantId) {
        Cart cart = getOrCreate(userId);
        CartItem existing = findItem(cart, variantId);
        if (existing != null) {
            cart.getItems().remove(existing);
            cartRepository.save(cart);
        }
        return toDto(cart);
    }

    @Transactional
    public void clear(Cart cart) {
        cart.getItems().clear();
        cartRepository.save(cart);
    }

    private static CartItem findItem(Cart cart, Long variantId) {
        return cart.getItems().stream()
                .filter(i -> i.getVariant().getId().equals(variantId))
                .findFirst()
                .orElse(null);
    }

    public static CartDto toDto(Cart cart) {
        List<CartItemDto> items = cart.getItems().stream()
                .map(CartService::toItemDto)
                .toList();
        int itemCount = items.stream().mapToInt(CartItemDto::qty).sum();
        BigDecimal subtotal = items.stream()
                .map(CartItemDto::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new CartDto(items, itemCount, subtotal);
    }

    private static CartItemDto toItemDto(CartItem item) {
        ProductVariant variant = item.getVariant();
        BigDecimal lineTotal = variant.getSellingPrice()
                .multiply(BigDecimal.valueOf(item.getQty()))
                .setScale(2, RoundingMode.HALF_UP);
        return new CartItemDto(
                variant.getId(),
                variant.getProduct().getName(),
                variant.getProduct().getSlug(),
                variant.getLabel(),
                variant.getSku(),
                variant.getMrp(),
                variant.getSellingPrice(),
                item.getQty(),
                variant.getStockQty(),
                lineTotal,
                variant.getStockQty() >= item.getQty());
    }
}
