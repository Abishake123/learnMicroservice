package com.shoplite.catalog.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Catalog's side of the two extra exchange types.
 *   DIRECT  shoplite.alerts         catalog PUBLISHES here (order-service owns the queues)
 *   FANOUT  shoplite.announcements  catalog has its OWN queue, so it gets a copy too
 */
@Configuration
class ExchangeTypesConfig {

    static final String ALERTS = "shoplite.alerts";
    static final String ANNOUNCEMENTS = "shoplite.announcements";
    static final String ANNOUNCEMENT_QUEUE = "catalog.announcements";

    @Bean DirectExchange alerts() { return new DirectExchange(ALERTS, true, false); }
    @Bean FanoutExchange announcements() { return new FanoutExchange(ANNOUNCEMENTS, true, false); }
    @Bean Queue announcementQueue() { return QueueBuilder.durable(ANNOUNCEMENT_QUEUE).build(); }
    @Bean Binding announcementBinding() { return BindingBuilder.bind(announcementQueue()).to(announcements()); }
}
