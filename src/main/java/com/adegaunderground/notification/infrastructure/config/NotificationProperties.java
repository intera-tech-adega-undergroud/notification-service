package com.adegaunderground.notification.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "notification")
public record NotificationProperties(
        String timezone,
        Email email,
        Retry retry
) {

    public record Email(String provider, String from, List<String> boardRecipients) {
    }

    /**
     * delay: tempo que a mensagem espera na fila de espera antes de nova tentativa.
     * maxAttempts: quantas novas tentativas antes de ir para a DLQ.
     */
    public record Retry(Duration delay, int maxAttempts) {
    }
}
