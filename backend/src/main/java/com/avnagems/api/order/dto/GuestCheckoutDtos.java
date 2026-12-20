package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class GuestCheckoutDtos {

    private GuestCheckoutDtos() {}

    public record ItemInput(
            @NotNull Long variantId,
            @Min(1) int qty) {}

    public record AddressInput(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Pincode must be a valid 6-digit Indian pincode") String pincode,
            @NotBlank @Pattern(regexp = "^[0-9]{10}$", message = "Phone must be 10 digits") String phone) {}

    public record QuoteRequest(
            @NotNull @Valid List<ItemInput> items,
            @NotNull PaymentMode paymentMode,
            @Size(max = 40) String couponCode) {}

    public record PlaceOrderRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull @Valid AddressInput address,
            @NotEmpty @Valid List<ItemInput> items,
            @NotNull PaymentMode paymentMode,
            @Size(max = 40) String couponCode) {}

    public record OrderCreateResult(
            OrderDto order,
            com.avnagems.api.payment.dto.PaymentInitResponse payment,
            String guestToken) {}

    public record VerifyPaymentRequest(
            @NotNull Long orderId,
            @NotBlank String guestToken,
            @NotBlank String razorpayOrderId,
            @NotBlank String razorpayPaymentId,
            @NotBlank String razorpaySignature) {}
}
