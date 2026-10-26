package com.adegaunderground.notification.domain.model;

/**
 * Gravidade de um alerta de estoque. A regra de classificação mora no domínio.
 */
public enum StockAlertSeverity {

    CRITICAL("Estoque negativo, provável entrada não registrada"),
    HIGH("Estoque zerado"),
    MEDIUM("Estoque abaixo do mínimo");

    private final String message;

    StockAlertSeverity(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }

    public static StockAlertSeverity classify(int currentQuantity) {
        if (currentQuantity < 0) {
            return CRITICAL;
        }
        if (currentQuantity == 0) {
            return HIGH;
        }
        return MEDIUM;
    }
}
