package com.shoplite.order.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The two extra exchange types, next to the TOPIC exchange used by the order flow.
 *
 *   DIRECT  shoplite.alerts         key must match EXACTLY   (low-stock / out-of-stock)
 *   FANOUT  shoplite.announcements  key is ignored           (every bound queue gets a copy)
 *   TOPIC   shoplite.events         key matches a PATTERN    (the audit queue below uses "order.*")
 */
@Configuration
class ExchangeTypesConfig {

    static final String ALERTS = "shoplite.alerts";
    static final String ANNOUNCEMENTS = "shoplite.announcements";
    static final String EVENTS = "shoplite.events";

    static final String LOW_STOCK_QUEUE = "order.alerts.low-stock";
    static final String OUT_OF_STOCK_QUEUE = "order.alerts.out-of-stock";
    static final String ANNOUNCEMENT_QUEUE = "order.announcements";
    static final String AUDIT_QUEUE = "order.audit";

    // ---- DIRECT ----
    @Bean DirectExchange alerts() { return new DirectExchange(ALERTS, true, false); }
    @Bean Queue lowStockQueue() { return QueueBuilder.durable(LOW_STOCK_QUEUE).build(); }
    @Bean Queue outOfStockQueue() { return QueueBuilder.durable(OUT_OF_STOCK_QUEUE).build(); }
    @Bean Binding lowStockBinding() { return BindingBuilder.bind(lowStockQueue()).to(alerts()).with("low-stock"); }
    @Bean Binding outOfStockBinding() { return BindingBuilder.bind(outOfStockQueue()).to(alerts()).with("out-of-stock"); }

    // ---- FANOUT ----
    @Bean FanoutExchange announcements() { return new FanoutExchange(ANNOUNCEMENTS, true, false); }
    @Bean Queue announcementQueue() { return QueueBuilder.durable(ANNOUNCEMENT_QUEUE).build(); }
    @Bean Binding announcementBinding() { return BindingBuilder.bind(announcementQueue()).to(announcements()); }

    // ---- TOPIC (wildcard) ----
    @Bean Queue auditQueue() { return QueueBuilder.durable(AUDIT_QUEUE).build(); }
    @Bean Binding auditBinding(TopicExchange events) { return BindingBuilder.bind(auditQueue()).to(events).with("order.*"); }
}
