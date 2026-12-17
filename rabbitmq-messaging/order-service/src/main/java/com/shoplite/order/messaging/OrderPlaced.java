package com.shoplite.order.messaging;

import java.util.List;

/** Event: "an order was placed". Order publishes it; catalog consumes it. Catalog has its own copy of this shape. */
public record OrderPlaced(Long orderId, List<Item> items) {

    public record Item(Long productId, int quantity) {}
}
