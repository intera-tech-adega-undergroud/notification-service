package com.adegaunderground.notification.infrastructure.config;

import com.adegaunderground.notification.adapter.out.email.GmailEmailSenderAdapter;
import com.adegaunderground.notification.adapter.out.email.StubEmailSenderAdapter;
import com.adegaunderground.notification.application.port.out.EmailSenderPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Escolhe o adapter de e-mail por configuração (NOTIFICATION_EMAIL_PROVIDER): stub (padrão) ou gmail.
 */
@Configuration
public class EmailSenderConfiguration {

    @Bean
    @ConditionalOnProperty(name = "notification.email.provider", havingValue = "gmail")
    public EmailSenderPort gmailEmailSender(JavaMailSender mailSender, NotificationProperties properties) {
        return new GmailEmailSenderAdapter(
                mailSender,
                properties.email().from(),
                properties.email().boardRecipients());
    }

    @Bean
    @ConditionalOnProperty(name = "notification.email.provider", havingValue = "stub", matchIfMissing = true)
    public EmailSenderPort stubEmailSender(NotificationProperties properties) {
        return new StubEmailSenderAdapter(properties.email().boardRecipients());
    }
}
