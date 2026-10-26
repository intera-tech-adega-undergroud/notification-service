package com.adegaunderground.notification.infrastructure.config;

import com.adegaunderground.notification.adapter.in.messaging.StockAlertRabbitListener;
import com.adegaunderground.notification.adapter.in.messaging.StockAlertRetryHandler;
import com.adegaunderground.notification.adapter.out.template.HtmlStockAlertTemplateRenderer;
import com.adegaunderground.notification.application.port.in.ProcessStockAlertUseCase;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import com.adegaunderground.notification.application.port.out.StockAlertRegistryPort;
import com.adegaunderground.notification.application.port.out.TemplateRendererPort;
import com.adegaunderground.notification.application.usecase.ProcessStockAlertInteractor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZoneId;

@Configuration
public class UseCaseBeanConfiguration {

    @Bean
    public ZoneId businessZone(NotificationProperties properties) {
        return ZoneId.of(properties.timezone());
    }

    @Bean
    public TemplateRendererPort templateRenderer(ZoneId businessZone) {
        return new HtmlStockAlertTemplateRenderer(businessZone);
    }

    @Bean
    public ProcessStockAlertUseCase processStockAlertUseCase(StockAlertRegistryPort registry,
                                                             TemplateRendererPort templateRenderer,
                                                             EmailSenderPort emailSender,
                                                             ZoneId businessZone,
                                                             PlatformTransactionManager transactionManager) {
        ProcessStockAlertInteractor interactor =
                new ProcessStockAlertInteractor(registry, templateRenderer, emailSender, businessZone);
        return new TransactionalProcessStockAlertUseCase(interactor, new TransactionTemplate(transactionManager));
    }

    @Bean
    public JsonMapper stockAlertJsonMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    @Bean
    public StockAlertRetryHandler stockAlertRetryHandler(RabbitTemplate rabbitTemplate,
                                                         NotificationProperties properties) {
        return new StockAlertRetryHandler(rabbitTemplate, properties.retry().maxAttempts());
    }

    @Bean
    public StockAlertRabbitListener stockAlertRabbitListener(ProcessStockAlertUseCase useCase,
                                                             StockAlertRetryHandler retryHandler,
                                                             JsonMapper stockAlertJsonMapper) {
        return new StockAlertRabbitListener(useCase, retryHandler, stockAlertJsonMapper);
    }
}
