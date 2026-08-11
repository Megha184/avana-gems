package com.avnagems.api.account.dto;

public record AddressDto(
        Long id,
        String name,
        String line1,
        String line2,
        String city,
        String state,
        String pincode,
        String phone,
        boolean isDefault) {
}
