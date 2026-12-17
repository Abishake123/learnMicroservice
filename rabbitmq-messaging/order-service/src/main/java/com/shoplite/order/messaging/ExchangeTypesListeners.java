package com.shoplite.order.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import java.util.Map;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** One listener per queue. Each log line says which exchange type delivered it. */
@Component
class ExchangeTypesListeners {

    private static final Logger log = LoggerFactory.getLogger(ExchangeTypesListeners.class);

    // DIRECT: only messages published with the key "low-stock" land here
    @RabbitListener(queues = ExchangeTypesConfig.LOW_STOCK_QUEUE)
    void onLowStock(StockAlert alert) {
        log.warn("[DIRECT  low-stock]    {} ({}) has only {} left", alert.name(), alert.sku(), alert.remaining());
    }

    // DIRECT: only messages published with the key "out-of-stock" land here
    @RabbitListener(queues = ExchangeTypesConfig.OUT_OF_STOCK_QUEUE)
    void onOutOfStock(StockAlert alert) {
        log.error("[DIRECT  out-of-stock] {} ({}) is SOLD OUT", alert.name(), alert.sku());
    }

    // FANOUT: a copy of every announcement, whatever its routing key
    @RabbitListener(queues = ExchangeTypesConfig.ANNOUNCEMENT_QUEUE)
    void onAnnouncement(Announcement a) {
        log.info("[FANOUT  order-service] \"{}\" (from {})", a.message(), a.sentBy());
    }

    // TOPIC: pattern "order.*" matches order.placed AND order.result
    @RabbitListener(queues = ExchangeTypesConfig.AUDIT_QUEUE)
    void onAudit(Map<String, Object> body, @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String key) {
        log.info("[TOPIC   audit order.*] key={} orderId={}", key, body.get("orderId"));
    }
}
