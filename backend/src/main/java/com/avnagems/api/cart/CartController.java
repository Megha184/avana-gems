package com.avnagems.api.cart;

import com.avnagems.api.cart.dto.AddItemRequest;
import com.avnagems.api.cart.dto.CartDto;
import com.avnagems.api.cart.dto.UpdateItemRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService service;

    public CartController(CartService service) {
        this.service = service;
    }

    @GetMapping
    public CartDto view(Principal principal) {
        return service.view(Long.valueOf(principal.getName()));
    }

    @PostMapping("/items")
    public CartDto addItem(Principal principal, @Valid @RequestBody AddItemRequest req) {
        return service.addItem(Long.valueOf(principal.getName()), req);
    }

    @PatchMapping("/items/{variantId}")
    public CartDto updateItem(Principal principal, @PathVariable Long variantId,
            @Valid @RequestBody UpdateItemRequest req) {
        return service.updateItem(Long.valueOf(principal.getName()), variantId, req.qty());
    }

    @DeleteMapping("/items/{variantId}")
    public CartDto removeItem(Principal principal, @PathVariable Long variantId) {
        return service.removeItem(Long.valueOf(principal.getName()), variantId);
    }
}
