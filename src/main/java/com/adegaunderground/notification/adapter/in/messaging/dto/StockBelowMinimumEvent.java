package com.adegaunderground.notification.adapter.in.messaging.dto;

import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;

/**
 * Contrato JSON publicado pelo monólito. Campos ausentes chegam como null e são rejeitados no domínio.
 */
public record StockBelowMinimumEvent(
        String eventId,
        Integer productId,
        String productName,
        Integer currentQuantity,
        Integer minimumQuantity,
        String occurredAt
) {

    public ProcessStockAlertCommand toCommand() {
        return new ProcessStockAlertCommand(
                eventId, productId, productName, currentQuantity, minimumQuantity, occurredAt);
    }
}
