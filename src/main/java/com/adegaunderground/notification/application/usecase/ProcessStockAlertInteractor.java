package com.adegaunderground.notification.application.usecase;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;
import com.adegaunderground.notification.application.port.in.ProcessStockAlertUseCase;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import com.adegaunderground.notification.application.port.out.StockAlertRegistryPort;
import com.adegaunderground.notification.application.port.out.TemplateRendererPort;
import com.adegaunderground.notification.domain.model.StockAlert;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Orquestra o alerta: valida, reserva (produto, dia), renderiza e envia.
 * Não conhece RabbitMQ, banco nem SMTP; a transação é aplicada por um decorator na infraestrutura.
 */
public class ProcessStockAlertInteractor implements ProcessStockAlertUseCase {

    private final StockAlertRegistryPort registry;
    private final TemplateRendererPort templateRenderer;
    private final EmailSenderPort emailSender;
    private final ZoneId businessZone;

    public ProcessStockAlertInteractor(StockAlertRegistryPort registry,
                                       TemplateRendererPort templateRenderer,
                                       EmailSenderPort emailSender,
                                       ZoneId businessZone) {
        this.registry = Objects.requireNonNull(registry);
        this.templateRenderer = Objects.requireNonNull(templateRenderer);
        this.emailSender = Objects.requireNonNull(emailSender);
        this.businessZone = Objects.requireNonNull(businessZone);
    }

    @Override
    public ProcessStockAlertResult process(ProcessStockAlertCommand command) {
        StockAlert alert = StockAlert.of(
                command.eventId(),
                command.productId(),
                command.productName(),
                command.currentQuantity(),
                command.minimumQuantity(),
                command.occurredAt()
        );

        if (!alert.requiresAlert()) {
            return ProcessStockAlertResult.IGNORED_ABOVE_MINIMUM;
        }

        StockAlertSeverity severity = alert.severity();
        LocalDate referenceDate = alert.referenceDate(businessZone);

        if (!registry.tryRegister(alert, referenceDate, severity)) {
            return ProcessStockAlertResult.ALREADY_SENT_TODAY;
        }

        EmailMessage message = templateRenderer.renderStockAlert(alert, severity);
        emailSender.send(message);
        return ProcessStockAlertResult.SENT;
    }
}
