package com.shoplite.order.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

/** The caller sends only what and how many. Names and prices come back from catalog by message. */
public record CreateOrderRequest(
        @NotBlank @Email String customerEmail,
        @NotEmpty List<@Valid @NotNull Item> items) {

    public record Item(@NotNull Long productId, @Min(1) int quantity) {
    }
}
