package com.adegaunderground.notification.domain.model;

import com.adegaunderground.notification.domain.exception.InvalidStockAlertException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/**
 * Alerta de estoque de um produto. Objeto de domínio puro (sem Spring).
 */
public record StockAlert(
        UUID eventId,
        int productId,
        String productName,
        int currentQuantity,
        int minimumQuantity,
        OffsetDateTime occurredAt
) {

    public StockAlert {
        if (eventId == null) {
            throw new InvalidStockAlertException("eventId é obrigatório");
        }
        if (productId <= 0) {
            throw new InvalidStockAlertException("productId deve ser positivo: " + productId);
        }
        if (productName == null || productName.isBlank()) {
            throw new InvalidStockAlertException("productName é obrigatório");
        }
        if (minimumQuantity < 0) {
            throw new InvalidStockAlertException("minimumQuantity não pode ser negativo: " + minimumQuantity);
        }
        if (occurredAt == null) {
            throw new InvalidStockAlertException("occurredAt é obrigatório");
        }
    }

    /**
     * Cria o alerta a partir dos valores brutos do evento, validando cada campo.
     */
    public static StockAlert of(String eventId,
                                Integer productId,
                                String productName,
                                Integer currentQuantity,
                                Integer minimumQuantity,
                                String occurredAt) {
        return new StockAlert(
                parseUuid(eventId),
                required(productId, "productId"),
                productName,
                required(currentQuantity, "currentQuantity"),
                required(minimumQuantity, "minimumQuantity"),
                parseDateTime(occurredAt)
        );
    }

    /** Saldo menor ou igual ao mínimo exige alerta. */
    public boolean requiresAlert() {
        return currentQuantity <= minimumQuantity;
    }

    public StockAlertSeverity severity() {
        return StockAlertSeverity.classify(currentQuantity);
    }

    /** Dia do calendário do alerta no fuso informado (fechamento às 23h59). */
    public LocalDate referenceDate(ZoneId zone) {
        return occurredAt.atZoneSameInstant(zone).toLocalDate();
    }

    private static int required(Integer value, String field) {
        if (value == null) {
            throw new InvalidStockAlertException(field + " é obrigatório");
        }
        return value;
    }

    private static UUID parseUuid(String value) {
        if (value == null) {
            throw new InvalidStockAlertException("eventId é obrigatório");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new InvalidStockAlertException("eventId inválido: " + value, e);
        }
    }

    private static OffsetDateTime parseDateTime(String value) {
        if (value == null) {
            throw new InvalidStockAlertException("occurredAt é obrigatório");
        }
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidStockAlertException("occurredAt inválido (esperado ISO-8601 com offset): " + value, e);
        }
    }
}
