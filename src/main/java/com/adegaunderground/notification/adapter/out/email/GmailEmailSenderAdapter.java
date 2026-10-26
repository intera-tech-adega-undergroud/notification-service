package com.adegaunderground.notification.adapter.out.email;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import com.adegaunderground.notification.domain.exception.NotificationDeliveryException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Envio real via SMTP do Gmail (senha de app). Ativado com NOTIFICATION_EMAIL_PROVIDER=gmail.
 */
public class GmailEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(GmailEmailSenderAdapter.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final List<String> recipients;

    public GmailEmailSenderAdapter(JavaMailSender mailSender, String from, List<String> recipients) {
        if (from == null || from.isBlank()) {
            throw new IllegalStateException("GMAIL_USERNAME não configurado (obrigatório com o provedor gmail)");
        }
        if (recipients == null || recipients.isEmpty()) {
            throw new IllegalStateException("NOTIFICATION_BOARD_RECIPIENTS não configurado");
        }
        this.mailSender = mailSender;
        this.from = from;
        this.recipients = List.copyOf(recipients);
    }

    @Override
    public void send(EmailMessage message) {
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(recipients.toArray(String[]::new));
            helper.setSubject(message.subject());
            helper.setText(message.htmlBody(), true);
            mailSender.send(mime);
            log.info("email_sent provider=gmail recipients={} subject=\"{}\"", recipients, message.subject());
        } catch (MailException | MessagingException e) {
            throw new NotificationDeliveryException("Falha ao enviar e-mail pelo Gmail", e);
        }
    }
}
