package com.avnagems.api.coupon;

import com.avnagems.api.coupon.dto.CouponDto;
import com.avnagems.api.coupon.dto.CouponWriteRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin coupon CRUD. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher. (Requirement 3.13)
 */
@RestController
@RequestMapping("/api/admin/coupons")
public class AdminCouponController {

    private final CouponService service;

    public AdminCouponController(CouponService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CouponDto create(@Valid @RequestBody CouponWriteRequest req) {
        return service.create(req);
    }

    /** All coupons including inactive ones. */
    @GetMapping
    public List<CouponDto> list() {
        return service.list();
    }

    @PutMapping("/{id}")
    public CouponDto update(@PathVariable Long id,
                            @Valid @RequestBody CouponWriteRequest req) {
        return service.update(id, req);
    }

    /** Deactivates the coupon (soft delete); unknown id yields a {@code {code, message}} 404. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long id) {
        service.deactivate(id);
    }
}
