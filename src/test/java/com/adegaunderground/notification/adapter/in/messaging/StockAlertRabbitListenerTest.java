package com.adegaunderground.notification.adapter.in.messaging;

import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;
import com.adegaunderground.notification.application.port.in.ProcessStockAlertUseCase;
import com.adegaunderground.notification.domain.exception.InvalidStockAlertException;
import com.adegaunderground.notification.domain.exception.NotificationDeliveryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StockAlertRabbitListenerTest {

    private static final String VALID_JSON = """
            {"eventId":"3f1c2a9e-8b7d-4c6e-9a1f-2b3c4d5e6f70","productId":1,"productName":"Heineken",
             "currentQuantity":2,"minimumQuantity":10,"occurredAt":"2026-10-25T21:00:00-03:00"}
            """;

    private ProcessStockAlertUseCase useCase;
    private RabbitTemplate rabbitTemplate;
    private StockAlertRabbitListener listener;

    @BeforeEach
    void setUp() {
        useCase = mock(ProcessStockAlertUseCase.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        listener = new StockAlertRabbitListener(
                useCase, new StockAlertRetryHandler(rabbitTemplate, 3), JsonMapper.builder().build());
    }

    private static Message message(String body, Integer retryCount) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        if (retryCount != null) {
            properties.setHeader(StockAlertMessaging.RETRY_COUNT_HEADER, retryCount);
        }
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }

    @Test
    void deserializesAndDelegatesToUseCase() {
        when(useCase.process(any())).thenReturn(ProcessStockAlertResult.SENT);

        listener.onMessage(message(VALID_JSON, null));

        ArgumentCaptor<ProcessStockAlertCommand> captor = ArgumentCaptor.forClass(ProcessStockAlertCommand.class);
        verify(useCase).process(captor.capture());
        assertThat(captor.getValue().productName()).isEqualTo("Heineken");
        assertThat(captor.getValue().currentQuantity()).isEqualTo(2);
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void invalidJsonGoesStraightToDlq() {
        assertThatThrownBy(() -> listener.onMessage(message("{isto nao e json", null)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(useCase, rabbitTemplate);
    }

    @Test
    void invalidEventGoesStraightToDlqWithoutRetry() {
        when(useCase.process(any())).thenThrow(new InvalidStockAlertException("productName é obrigatório"));

        assertThatThrownBy(() -> listener.onMessage(message(VALID_JSON, null)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void deliveryFailureIsSentToWaitQueueWithIncrementedCounter() {
        when(useCase.process(any())).thenThrow(new NotificationDeliveryException("smtp fora", null));

        listener.onMessage(message(VALID_JSON, 1));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq(StockAlertMessaging.RETRY_EXCHANGE),
                eq(StockAlertMessaging.WAIT_ROUTING_KEY), captor.capture());
        assertThat(StockAlertRetryHandler.currentRetryCount(captor.getValue())).isEqualTo(2);
    }

    @Test
    void deliveryFailureAfterLastRetryGoesToDlq() {
        when(useCase.process(any())).thenThrow(new NotificationDeliveryException("smtp fora", null));

        assertThatThrownBy(() -> listener.onMessage(message(VALID_JSON, 3)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verify(rabbitTemplate, never()).send(any(String.class), any(String.class), any(Message.class));
    }
}
