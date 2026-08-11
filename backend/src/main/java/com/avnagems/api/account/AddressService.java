package com.avnagems.api.account;

import com.avnagems.api.account.dto.AddressDto;
import com.avnagems.api.account.dto.AddressWriteRequest;
import com.avnagems.api.common.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {

    private final AddressRepository repository;

    public AddressService(AddressRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<AddressDto> list(Long userId) {
        return repository.findByUserIdOrderByIsDefaultDescIdDesc(userId).stream()
                .map(AddressService::toDto)
                .toList();
    }

    @Transactional
    public AddressDto create(Long userId, AddressWriteRequest req) {
        if (req.makeDefault()) {
            List<Address> existingDefaults = repository.findByUserIdAndIsDefaultTrue(userId);
            for (Address existing : existingDefaults) {
                existing.setDefault(false);
                repository.save(existing);
            }
        }

        Address address = new Address();
        address.setUserId(userId);
        address.setName(req.name());
        address.setLine1(req.line1());
        address.setLine2(req.line2());
        address.setCity(req.city());
        address.setState(req.state());
        address.setPincode(req.pincode());
        address.setPhone(req.phone());
        address.setDefault(req.makeDefault());

        Address saved = repository.save(address);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public Address get(Long userId, Long addressId) {
        return repository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Address not found"));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Address address = get(userId, id);
        repository.delete(address);
    }

    private static AddressDto toDto(Address a) {
        return new AddressDto(
                a.getId(), a.getName(), a.getLine1(), a.getLine2(), a.getCity(),
                a.getState(), a.getPincode(), a.getPhone(), a.isDefault());
    }
}
