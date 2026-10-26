package com.adegaunderground.notification.adapter.in.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * Retry com atraso (TTL + DLX nativo, decisão D3).
 *
 * Em vez de tentar de novo na hora, a mensagem é publicada na fila de espera, que não tem consumidor.
 * Quando o TTL expira, o próprio RabbitMQ a devolve para a fila principal. Esgotadas as tentativas,
 * a mensagem é rejeitada e o RabbitMQ a envia para a DLQ.
 */
public class StockAlertRetryHandler {

    private static final Logger log = LoggerFactory.getLogger(StockAlertRetryHandler.class);

    private final RabbitTemplate rabbitTemplate;
    private final int maxRetries;

    public StockAlertRetryHandler(RabbitTemplate rabbitTemplate, int maxRetries) {
        this.rabbitTemplate = rabbitTemplate;
        this.maxRetries = maxRetries;
    }

    public void scheduleRetryOrReject(Message message, String eventId, Exception cause) {
        int retries = currentRetryCount(message);

        if (retries >= maxRetries) {
            log.error("stock_alert_retries_exhausted eventId={} retries={} destination=dlq error=\"{}\"",
                    eventId, retries, cause.getMessage());
            throw new AmqpRejectAndDontRequeueException(
                    "Tentativas esgotadas para o evento " + eventId, cause);
        }

        int next = retries + 1;
        message.getMessageProperties().setHeader(StockAlertMessaging.RETRY_COUNT_HEADER, next);
        rabbitTemplate.send(StockAlertMessaging.RETRY_EXCHANGE, StockAlertMessaging.WAIT_ROUTING_KEY, message);

        log.warn("stock_alert_retry_scheduled eventId={} attempt={}/{} queue={} error=\"{}\"",
                eventId, next, maxRetries, StockAlertMessaging.WAIT_QUEUE, cause.getMessage());
    }

    static int currentRetryCount(Message message) {
        Object value = message.getMessageProperties().getHeaders().get(StockAlertMessaging.RETRY_COUNT_HEADER);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }
}
