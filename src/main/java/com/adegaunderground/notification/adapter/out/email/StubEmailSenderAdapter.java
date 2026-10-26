package com.adegaunderground.notification.adapter.out.email;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Não envia nada: só registra no log. Padrão em ambiente local e testes (NOTIFICATION_EMAIL_PROVIDER=stub).
 */
public class StubEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(StubEmailSenderAdapter.class);

    private final List<String> recipients;

    public StubEmailSenderAdapter(List<String> recipients) {
        this.recipients = recipients == null ? List.of() : List.copyOf(recipients);
    }

    @Override
    public void send(EmailMessage message) {
        log.info("email_sent provider=stub recipients={} subject=\"{}\"", recipients, message.subject());
    }
}
