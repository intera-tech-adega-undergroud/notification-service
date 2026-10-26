package com.adegaunderground.notification.application.usecase;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import com.adegaunderground.notification.application.port.out.StockAlertRegistryPort;
import com.adegaunderground.notification.application.port.out.TemplateRendererPort;
import com.adegaunderground.notification.domain.exception.InvalidStockAlertException;
import com.adegaunderground.notification.domain.exception.NotificationDeliveryException;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProcessStockAlertInteractorTest {

    private static final String EVENT_ID = "3f1c2a9e-8b7d-4c6e-9a1f-2b3c4d5e6f70";

    private StockAlertRegistryPort registry;
    private TemplateRendererPort renderer;
    private EmailSenderPort sender;
    private ProcessStockAlertInteractor interactor;

    @BeforeEach
    void setUp() {
        registry = mock(StockAlertRegistryPort.class);
        renderer = mock(TemplateRendererPort.class);
        sender = mock(EmailSenderPort.class);
        interactor = new ProcessStockAlertInteractor(registry, renderer, sender, ZoneId.of("America/Sao_Paulo"));
        when(renderer.renderStockAlert(any(), any())).thenReturn(new EmailMessage("assunto", "<p>corpo</p>"));
    }

    private static ProcessStockAlertCommand command(int current, int minimum) {
        return new ProcessStockAlertCommand(EVENT_ID, 7, "Pringles", current, minimum, "2026-10-25T21:00:00-03:00");
    }

    @Test
    void sendsEmailWhenFirstAlertOfTheDay() {
        when(registry.tryRegister(any(), any(), any())).thenReturn(true);

        ProcessStockAlertResult result = interactor.process(command(-1, 5));

        assertThat(result).isEqualTo(ProcessStockAlertResult.SENT);
        verify(registry).tryRegister(any(), eq(LocalDate.of(2026, 10, 25)), eq(StockAlertSeverity.CRITICAL));
        verify(sender).send(any());
    }

    @Test
    void doesNotSendWhenAlreadyAlertedToday() {
        when(registry.tryRegister(any(), any(), any())).thenReturn(false);

        ProcessStockAlertResult result = interactor.process(command(2, 5));

        assertThat(result).isEqualTo(ProcessStockAlertResult.ALREADY_SENT_TODAY);
        verify(sender, never()).send(any());
    }

    @Test
    void ignoresStockAboveMinimum() {
        ProcessStockAlertResult result = interactor.process(command(6, 5));

        assertThat(result).isEqualTo(ProcessStockAlertResult.IGNORED_ABOVE_MINIMUM);
        verifyNoInteractions(registry, sender);
    }

    @Test
    void propagatesDeliveryFailureSoTheTransactionIsRolledBack() {
        when(registry.tryRegister(any(), any(), any())).thenReturn(true);
        doThrow(new NotificationDeliveryException("smtp fora", null)).when(sender).send(any());

        assertThatThrownBy(() -> interactor.process(command(0, 5)))
                .isInstanceOf(NotificationDeliveryException.class);
    }

    @Test
    void rejectsInvalidCommandBeforeTouchingTheRegistry() {
        ProcessStockAlertCommand invalid =
                new ProcessStockAlertCommand("x", 7, "Pringles", 1, 5, "2026-10-25T21:00:00-03:00");

        assertThatThrownBy(() -> interactor.process(invalid)).isInstanceOf(InvalidStockAlertException.class);
        verifyNoInteractions(registry, sender);
    }
}
