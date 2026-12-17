package com.shoplite.catalog.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The broker layout this service needs. Spring creates anything missing when it connects.
 * The exchanges are declared by both services; declaring the same thing twice is harmless.
 */
@Configuration
class MessagingConfig {

    static final String EVENTS = "shoplite.events";
    static final String DEAD_LETTERS = "shoplite.dlx";
    static final String PLACED_QUEUE = "catalog.order-placed";
    static final String PLACED_KEY = "order.placed";
    static final String RESULT_KEY = "order.result";

    @Bean
    TopicExchange events() {
        return new TopicExchange(EVENTS, true, false);
    }

    @Bean
    DirectExchange deadLetters() {
        return new DirectExchange(DEAD_LETTERS, true, false);
    }

    @Bean
    Queue placedQueue() {
        return QueueBuilder.durable(PLACED_QUEUE)
                .deadLetterExchange(DEAD_LETTERS)
                .deadLetterRoutingKey(PLACED_QUEUE)
                .build();
    }

    @Bean
    Queue placedDeadLetterQueue() {
        return QueueBuilder.durable(PLACED_QUEUE + ".dlq").build();
    }

    @Bean
    Binding placedBinding() {
        return BindingBuilder.bind(placedQueue()).to(events()).with(PLACED_KEY);
    }

    @Bean
    Binding placedDeadLetterBinding() {
        return BindingBuilder.bind(placedDeadLetterQueue()).to(deadLetters()).with(PLACED_QUEUE);
    }

    @Bean
    MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
