package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductWriteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/products")
public class AdminCatalogController {

    private final AdminCatalogService admin;

    public AdminCatalogController(AdminCatalogService admin) {
        this.admin = admin;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail create(@Valid @RequestBody ProductWriteRequest req) {
        return admin.create(req);
    }

    @PutMapping("/{id}")
    public ProductDetail update(@PathVariable Long id,
                                @Valid @RequestBody ProductWriteRequest req) {
        return admin.update(id, req);
    }
}
