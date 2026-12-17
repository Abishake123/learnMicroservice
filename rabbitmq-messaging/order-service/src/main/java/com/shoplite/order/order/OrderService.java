package com.shoplite.order.order;

import com.shoplite.order.common.DownstreamException;
import com.shoplite.order.common.NotFoundException;
import com.shoplite.order.messaging.OrderEventPublisher;
import com.shoplite.order.messaging.OrderPlaced;
import com.shoplite.order.messaging.OrderResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository repository;
    private final OrderEventPublisher publisher;

    public OrderService(OrderRepository repository, OrderEventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }

    /**
     * Save the order as PENDING, then announce it. We do NOT ask catalog anything and do NOT wait:
     * catalog may be down, and the order is still accepted. save() runs in its own transaction.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OrderResponse create(CreateOrderRequest req) {
        var items = req.items().stream().map(i -> new OrderItem(i.productId(), i.quantity())).toList();
        CustomerOrder order = repository.save(new CustomerOrder(req.customerEmail(), items));
        try {
            publisher.orderPlaced(new OrderPlaced(order.getId(), order.getItems().stream()
                    .map(i -> new OrderPlaced.Item(i.getProductId(), i.getQuantity())).toList()));
        } catch (AmqpException e) { // broker unreachable: nobody will ever answer this order
            log.warn("Could not publish order {}: {}", order.getId(), e.getMessage());
            repository.findById(order.getId()).ifPresent(o -> {
                o.reject("message broker was unavailable");
                repository.save(o);
            });
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "message broker is unavailable", e);
        }
        log.info("Order {} accepted as PENDING and published", order.getId());
        return OrderResponse.from(order);
    }

    /** Called by the listener when catalog's answer arrives. Safe to call twice with the same answer. */
    public void applyResult(OrderResult result) {
        CustomerOrder order = repository.findById(result.orderId()).orElse(null);
        if (order == null) {
            log.warn("Answer for unknown order {} ignored", result.orderId());
            return;
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            log.info("Order {} is already {}; duplicate answer ignored", order.getId(), order.getStatus());
            return;
        }
        if (result.accepted()) {
            order.confirm(result.lines());
        } else {
            order.reject(result.reason());
        }
        log.info("Order {} is now {}", order.getId(), order.getStatus());
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return OrderResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> list(Pageable pageable) {
        return repository.findAll(pageable).map(OrderResponse::from);
    }

    private CustomerOrder find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Order " + id + " not found"));
    }
}
