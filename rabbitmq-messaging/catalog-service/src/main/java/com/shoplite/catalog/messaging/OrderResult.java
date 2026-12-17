package com.shoplite.catalog.messaging;

import java.math.BigDecimal;
import java.util.List;

/** Event to order: the decision. When accepted, lines carry the price snapshot. */
public record OrderResult(Long orderId, boolean accepted, String reason, List<Line> lines) {

    public record Line(Long productId, String sku, String name, BigDecimal unitPrice) {}
}
