package com.shoplite.order.order;

import com.shoplite.order.common.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderService {

    private final OrderRepository repository;

    public OrderService(OrderRepository repository) {
        this.repository = repository;
    }

    public OrderResponse create(CreateOrderRequest req) {
        var items = req.items().stream()
                .map(i -> new OrderItem(i.productId(), i.sku(), i.productName(), i.unitPrice(), i.quantity()))
                .toList();
        return OrderResponse.from(repository.save(new CustomerOrder(req.customerEmail(), items)));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return OrderResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> list(Pageable pageable) {
        return repository.findAll(pageable).map(OrderResponse::from);
    }

    public OrderResponse cancel(Long id) {
        CustomerOrder order = find(id);
        order.cancel();
        return OrderResponse.from(order);
    }

    private CustomerOrder find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Order " + id + " not found"));
    }
}
