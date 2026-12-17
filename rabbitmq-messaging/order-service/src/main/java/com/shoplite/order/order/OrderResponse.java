package com.shoplite.order.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, String customerEmail, OrderStatus status, String rejectionReason,
                            Instant createdAt, BigDecimal total, List<Line> items) {

    /** sku, productName, unitPrice and lineTotal are null while the order is PENDING or REJECTED. */
    public record Line(Long productId, String sku, String productName, BigDecimal unitPrice,
                       int quantity, BigDecimal lineTotal) {}

    static OrderResponse from(CustomerOrder o) {
        return new OrderResponse(o.getId(), o.getCustomerEmail(), o.getStatus(), o.getRejectionReason(),
                o.getCreatedAt(), o.getTotal(),
                o.getItems().stream()
                        .map(i -> new Line(i.getProductId(), i.getSku(), i.getProductName(),
                                i.getUnitPrice(), i.getQuantity(), i.lineTotal()))
                        .toList());
    }
}
