package com.adegaunderground.notification.domain.exception;

/**
 * O evento recebido não representa um alerta válido. Tentar de novo não resolve: vai direto para a DLQ.
 */
public class InvalidStockAlertException extends RuntimeException {

    public InvalidStockAlertException(String message) {
        super(message);
    }

    public InvalidStockAlertException(String message, Throwable cause) {
        super(message, cause);
    }
}
