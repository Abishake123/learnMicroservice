package com.shoplite.catalog.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
class AnnouncementListener {

    private static final Logger log = LoggerFactory.getLogger(AnnouncementListener.class);

    // FANOUT: same message that order-service's own queue received
    @RabbitListener(queues = ExchangeTypesConfig.ANNOUNCEMENT_QUEUE)
    void onAnnouncement(Announcement a) {
        log.info("[FANOUT  catalog-service] \"{}\" (from {})", a.message(), a.sentBy());
    }
}
