package com.adegaunderground.notification.domain.exception;

/**
 * Falha temporária ao entregar a notificação (ex.: Gmail fora do ar). Pode ser tentada de novo.
 */
public class NotificationDeliveryException extends RuntimeException {

    public NotificationDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
