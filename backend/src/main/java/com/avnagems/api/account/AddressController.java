package com.avnagems.api.account;

import com.avnagems.api.account.dto.AddressDto;
import com.avnagems.api.account.dto.AddressWriteRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/addresses")
public class AddressController {

    private final AddressService service;

    public AddressController(AddressService service) {
        this.service = service;
    }

    @GetMapping
    public List<AddressDto> list(Principal principal) {
        return service.list(Long.valueOf(principal.getName()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto create(Principal principal, @Valid @RequestBody AddressWriteRequest req) {
        return service.create(Long.valueOf(principal.getName()), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal principal, @PathVariable Long id) {
        service.delete(Long.valueOf(principal.getName()), id);
    }
}
