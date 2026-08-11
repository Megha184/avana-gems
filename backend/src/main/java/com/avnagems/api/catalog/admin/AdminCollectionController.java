package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.dto.CollectionDto;
import com.avnagems.api.catalog.dto.CollectionWriteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/collections")
public class AdminCollectionController {

    private final AdminCatalogService admin;

    public AdminCollectionController(AdminCatalogService admin) {
        this.admin = admin;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionDto create(@Valid @RequestBody CollectionWriteRequest req) {
        return admin.createCollection(req);
    }

    @PutMapping("/{id}")
    public CollectionDto update(@PathVariable Long id,
                                @Valid @RequestBody CollectionWriteRequest req) {
        return admin.updateCollection(id, req);
    }
}
