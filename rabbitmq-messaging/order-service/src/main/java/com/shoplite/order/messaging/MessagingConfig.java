package com.shoplite.order.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The broker layout this service needs. Spring creates anything missing when it connects.
 *
 *   order --order.placed--> [shoplite.events] --> catalog's queue
 *   order <--order.result-- [shoplite.events] <-- catalog
 *
 * Messages that fail for good go to the dead-letter exchange, then into the ".dlq" queue.
 */
@Configuration
class MessagingConfig {

    static final String EVENTS = "shoplite.events";
    static final String DEAD_LETTERS = "shoplite.dlx";
    static final String RESULT_QUEUE = "order.order-result";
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
    Queue resultQueue() {
        return QueueBuilder.durable(RESULT_QUEUE)
                .deadLetterExchange(DEAD_LETTERS)
                .deadLetterRoutingKey(RESULT_QUEUE)
                .build();
    }

    @Bean
    Queue resultDeadLetterQueue() {
        return QueueBuilder.durable(RESULT_QUEUE + ".dlq").build();
    }

    @Bean
    Binding resultBinding() {
        return BindingBuilder.bind(resultQueue()).to(events()).with(RESULT_KEY);
    }

    @Bean
    Binding resultDeadLetterBinding() {
        return BindingBuilder.bind(resultDeadLetterQueue()).to(deadLetters()).with(RESULT_QUEUE);
    }

    /** Messages travel as JSON text, so the two services need not share Java classes. */
    @Bean
    MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
