package com.adegaunderground.notification.adapter.in.messaging;

import com.adegaunderground.notification.adapter.in.messaging.dto.StockBelowMinimumEvent;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;
import com.adegaunderground.notification.application.port.in.ProcessStockAlertUseCase;
import com.adegaunderground.notification.domain.exception.InvalidStockAlertException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adapter de entrada: só desserializa e chama o caso de uso.
 *
 * O ack é feito pelo container depois que este método termina sem exceção (a mensagem só sai
 * da fila depois do processamento). Exceção AmqpRejectAndDontRequeueException = rejeita -> DLQ.
 */
public class StockAlertRabbitListener {

    private static final Logger log = LoggerFactory.getLogger(StockAlertRabbitListener.class);

    private final ProcessStockAlertUseCase useCase;
    private final StockAlertRetryHandler retryHandler;
    private final JsonMapper jsonMapper;

    public StockAlertRabbitListener(ProcessStockAlertUseCase useCase,
                                    StockAlertRetryHandler retryHandler,
                                    JsonMapper jsonMapper) {
        this.useCase = useCase;
        this.retryHandler = retryHandler;
        this.jsonMapper = jsonMapper;
    }

    @RabbitListener(queues = StockAlertMessaging.QUEUE)
    public void onMessage(Message message) {
        StockBelowMinimumEvent event;
        try {
            event = jsonMapper.readValue(message.getBody(), StockBelowMinimumEvent.class);
        } catch (JacksonException e) {
            log.error("stock_alert_invalid_payload destination=dlq error=\"{}\"", e.getMessage());
            throw new AmqpRejectAndDontRequeueException("Payload JSON inválido", e);
        }
        if (event == null) {
            log.error("stock_alert_invalid_payload destination=dlq error=\"corpo vazio\"");
            throw new AmqpRejectAndDontRequeueException("Payload vazio");
        }

        String eventId = event.eventId();
        try {
            ProcessStockAlertResult result = useCase.process(event.toCommand());
            log.info("stock_alert_processed eventId={} productId={} result={}",
                    eventId, event.productId(), result);
        } catch (InvalidStockAlertException e) {
            log.error("stock_alert_invalid_event eventId={} destination=dlq error=\"{}\"", eventId, e.getMessage());
            throw new AmqpRejectAndDontRequeueException("Evento inválido: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            retryHandler.scheduleRetryOrReject(message, eventId, e);
        }
    }
}
