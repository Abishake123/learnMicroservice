package com.shoplite.order.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

/**
 * Phase 1: the client supplies product details and price.
 * Phase 2 replaces this: order will look the price up from catalog over HTTP instead of trusting the caller.
 */
public record CreateOrderRequest(
        @NotBlank @Email String customerEmail,
        @NotEmpty @Valid List<Item> items) {

    public record Item(
            @NotNull Long productId,
            @NotBlank String sku,
            @NotBlank String productName,
            @NotNull @DecimalMin("0.01") BigDecimal unitPrice,
            @Min(1) int quantity) {
    }
}
