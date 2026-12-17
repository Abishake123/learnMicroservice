package com.shoplite.order.messaging;

import com.shoplite.order.order.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
class OrderResultListener {

    private static final Logger log = LoggerFactory.getLogger(OrderResultListener.class);

    private final OrderService orders;

    OrderResultListener(OrderService orders) {
        this.orders = orders;
    }

    /** Runs once per message. When it returns normally the message is acknowledged and leaves the queue. */
    @RabbitListener(queues = MessagingConfig.RESULT_QUEUE)
    void onResult(OrderResult result) {
        log.info("<<< answer for order {}: {}", result.orderId(),
                result.accepted() ? "accepted" : "rejected (" + result.reason() + ")");
        orders.applyResult(result);
    }
}
