package com.shoplite.order.messaging;

import java.math.BigDecimal;
import java.util.List;

/** Event: catalog's decision about an order. Consumed here. */
public record OrderResult(Long orderId, boolean accepted, String reason, List<Line> lines) {

    public record Line(Long productId, String sku, String name, BigDecimal unitPrice) {}
}
