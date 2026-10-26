package com.adegaunderground.notification.application.port.out;

import com.adegaunderground.notification.application.dto.EmailMessage;

/**
 * Envio de e-mail para a Diretoria.
 * Falhas temporárias devem ser lançadas como NotificationDeliveryException.
 */
public interface EmailSenderPort {

    void send(EmailMessage message);
}
