package com.shoplite.catalog.messaging;

import java.util.List;

/** Event from order: "an order was placed". This is catalog's own copy of the shape; no shared library. */
public record OrderPlaced(Long orderId, List<Item> items) {

    public record Item(Long productId, int quantity) {}
}
