package com.avnagems.api.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AddressWriteRequest(
        @NotBlank String name,
        @NotBlank String line1,
        String line2,
        @NotBlank String city,
        @NotBlank String state,
        @Pattern(regexp = "^[1-9][0-9]{5}$", message = "invalid pincode") String pincode,
        @NotBlank @Pattern(regexp = "^[0-9]{10}$", message = "invalid phone") String phone,
        boolean makeDefault) {
}
