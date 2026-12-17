package com.shoplite.order.messaging;

import com.shoplite.order.common.DownstreamException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Publishes to the FANOUT exchange. Note: no routing key. */
@RestController
@RequestMapping("/api/v1/announcements")
class AnnouncementController {

    record AnnouncementRequest(@NotBlank String message) {}

    private final RabbitTemplate rabbit;

    AnnouncementController(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @PostMapping
    ResponseEntity<Announcement> announce(@Valid @RequestBody AnnouncementRequest request) {
        var announcement = new Announcement(request.message(), "order-service");
        try {
            rabbit.convertAndSend(ExchangeTypesConfig.ANNOUNCEMENTS, "", announcement);
        } catch (AmqpException e) {
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "message broker is unavailable", e);
        }
        return ResponseEntity.accepted().body(announcement);
    }
}
