package com.shoplite.order.client;

import java.math.BigDecimal;

/** order's own view of a catalog product: only the fields it needs. Extra JSON fields are ignored. */
public record ProductDto(Long id, String sku, String name, BigDecimal price) {}
