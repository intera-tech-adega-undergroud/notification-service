package com.adegaunderground.notification.infrastructure.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.BELOW_MINIMUM_ROUTING_KEY;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.DEAD_LETTER_EXCHANGE;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.DLQ;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.DLQ_ROUTING_KEY;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.QUEUE;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.RETRY_EXCHANGE;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.RETRY_ROUTING_KEY;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.STOCK_EVENTS_EXCHANGE;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.WAIT_QUEUE;
import static com.adegaunderground.notification.adapter.in.messaging.StockAlertMessaging.WAIT_ROUTING_KEY;

/**
 * Declara exchanges, filas e bindings no RabbitMQ ao iniciar (declaração idempotente).
 */
@Configuration
public class RabbitTopologyConfiguration {

    @Bean
    public Declarables stockAlertTopology(NotificationProperties properties) {
        TopicExchange stockEvents = new TopicExchange(STOCK_EVENTS_EXCHANGE, true, false);
        DirectExchange retryExchange = new DirectExchange(RETRY_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);

        // Fila principal: mensagens rejeitadas vão para a DLX -> DLQ.
        Queue mainQueue = QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DLQ_ROUTING_KEY)
                .build();

        // Fila de espera: sem consumidor. Quando o TTL expira, volta para a fila principal.
        Queue waitQueue = QueueBuilder.durable(WAIT_QUEUE)
                .ttl((int) properties.retry().delay().toMillis())
                .deadLetterExchange(RETRY_EXCHANGE)
                .deadLetterRoutingKey(RETRY_ROUTING_KEY)
                .build();

        Queue deadLetterQueue = QueueBuilder.durable(DLQ).build();

        Binding mainFromStockEvents = BindingBuilder.bind(mainQueue).to(stockEvents).with(BELOW_MINIMUM_ROUTING_KEY);
        Binding mainFromRetry = BindingBuilder.bind(mainQueue).to(retryExchange).with(RETRY_ROUTING_KEY);
        Binding waitFromRetry = BindingBuilder.bind(waitQueue).to(retryExchange).with(WAIT_ROUTING_KEY);
        Binding dlqFromDlx = BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(DLQ_ROUTING_KEY);

        return new Declarables(
                stockEvents, retryExchange, deadLetterExchange,
                mainQueue, waitQueue, deadLetterQueue,
                mainFromStockEvents, mainFromRetry, waitFromRetry, dlqFromDlx);
    }
}
