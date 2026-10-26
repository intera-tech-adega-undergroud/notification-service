package com.adegaunderground.notification.application.dto;

/**
 * Dados brutos de um alerta, como chegaram do mensageiro. A validação acontece no domínio.
 */
public record ProcessStockAlertCommand(
        String eventId,
        Integer productId,
        String productName,
        Integer currentQuantity,
        Integer minimumQuantity,
        String occurredAt
) {
}
