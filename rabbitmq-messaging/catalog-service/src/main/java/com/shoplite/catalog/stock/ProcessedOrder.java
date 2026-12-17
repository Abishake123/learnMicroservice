package com.shoplite.catalog.stock;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Memory of orders already handled, with the answer we gave. A message can arrive twice
 * (the broker delivers at least once), and the second time we must not take stock again.
 */
@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {

    @Id
    private Long orderId; // assigned by order-service, not generated here

    @Column(nullable = false, length = 4000)
    private String resultJson;

    @Column(nullable = false)
    private Instant processedAt = Instant.now();

    protected ProcessedOrder() {}

    public ProcessedOrder(Long orderId, String resultJson) {
        this.orderId = orderId;
        this.resultJson = resultJson;
    }

    public Long getOrderId() { return orderId; }
    public String getResultJson() { return resultJson; }
    public Instant getProcessedAt() { return processedAt; }
}
