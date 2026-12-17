package com.shoplite.order.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderEventPublisher {

    private final RabbitTemplate rabbit;

    public OrderEventPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /** Sends to the exchange with a routing key; the broker decides which queues get a copy. */
    public void orderPlaced(OrderPlaced event) {
        rabbit.convertAndSend(MessagingConfig.EVENTS, MessagingConfig.PLACED_KEY, event);
    }
}
