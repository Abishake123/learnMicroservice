package com.shoplite.catalog.messaging;

import com.shoplite.catalog.stock.StockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
class OrderPlacedListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPlacedListener.class);

    private final StockService stock;
    private final RabbitTemplate rabbit;

    OrderPlacedListener(StockService stock, RabbitTemplate rabbit) {
        this.stock = stock;
        this.rabbit = rabbit;
    }

    /**
     * Runs once per message. Returning normally acknowledges it; throwing makes the container retry,
     * and after the last retry the message goes to the dead-letter queue.
     */
    @RabbitListener(queues = MessagingConfig.PLACED_QUEUE)
    void onOrderPlaced(OrderPlaced event) {
        log.info(">>> received order {} with {} line(s)", event.orderId(), event.items().size());
        var reservation = stock.reserve(event);      // database work, in its own transaction
        OrderResult result = reservation.result();
        rabbit.convertAndSend(MessagingConfig.EVENTS, MessagingConfig.RESULT_KEY, result);   // TOPIC

        // DIRECT: the routing key decides which queue gets the alert
        reservation.lowStock().forEach(a -> rabbit.convertAndSend(ExchangeTypesConfig.ALERTS, "low-stock", a));
        reservation.soldOut().forEach(a -> rabbit.convertAndSend(ExchangeTypesConfig.ALERTS, "out-of-stock", a));
        log.info("<<< answered order {}: {}", event.orderId(), result.accepted() ? "accepted" : "rejected");
    }
}
