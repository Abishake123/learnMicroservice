package com.shoplite.order.order;

import com.shoplite.order.messaging.OrderResult;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Aggregate root. ("Order" is a reserved SQL word, hence the table name "orders".) */
@Entity
@Table(name = "orders")
public class CustomerOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String customerEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PENDING;

    private String rejectionReason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false)
    private List<OrderItem> items = new ArrayList<>();

    protected CustomerOrder() {}

    public CustomerOrder(String customerEmail, List<OrderItem> items) {
        this.customerEmail = customerEmail;
        this.items.addAll(items);
    }

    /** Catalog reserved the stock: copy the price snapshot onto the lines and total it. */
    public void confirm(List<OrderResult.Line> lines) {
        for (OrderItem item : items) {
            lines.stream().filter(l -> l.productId().equals(item.getProductId())).findFirst()
                    .ifPresent(l -> item.price(l.sku(), l.name(), l.unitPrice()));
        }
        this.total = items.stream().map(OrderItem::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.status = OrderStatus.CONFIRMED;
    }

    public void reject(String reason) {
        this.status = OrderStatus.REJECTED;
        this.rejectionReason = reason;
    }

    public Long getId() { return id; }
    public String getCustomerEmail() { return customerEmail; }
    public OrderStatus getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getCreatedAt() { return createdAt; }
    public BigDecimal getTotal() { return total; }
    public List<OrderItem> getItems() { return items; }
}
