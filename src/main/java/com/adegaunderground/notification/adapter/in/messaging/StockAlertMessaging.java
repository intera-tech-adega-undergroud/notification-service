package com.adegaunderground.notification.adapter.in.messaging;

/**
 * Nomes da topologia RabbitMQ do alerta de estoque (vhost "adega").
 *
 * Fluxo:
 *   adega.stock.events --(stock.below-minimum)--> notification.stock-alert  (fila principal)
 *   falha temporária: listener publica em notification.stock-alert.retry --(wait)--> ...wait.30s
 *   após o TTL, o RabbitMQ devolve via DLX: notification.stock-alert.retry --(retry)--> fila principal
 *   tentativas esgotadas ou payload inválido: rejeição --> notification.stock-alert.dlx --(dlq)--> ...dlq
 */
public final class StockAlertMessaging {

    /** Exchange do monólito para eventos de estoque (contrato compartilhado). */
    public static final String STOCK_EVENTS_EXCHANGE = "adega.stock.events";
    public static final String BELOW_MINIMUM_ROUTING_KEY = "stock.below-minimum";

    public static final String QUEUE = "notification.stock-alert";

    public static final String RETRY_EXCHANGE = "notification.stock-alert.retry";
    public static final String WAIT_QUEUE = "notification.stock-alert.wait.30s";
    public static final String WAIT_ROUTING_KEY = "wait";
    public static final String RETRY_ROUTING_KEY = "retry";

    public static final String DEAD_LETTER_EXCHANGE = "notification.stock-alert.dlx";
    public static final String DLQ = "notification.stock-alert.dlq";
    public static final String DLQ_ROUTING_KEY = "dlq";

    /** Header com o número de novas tentativas já feitas. */
    public static final String RETRY_COUNT_HEADER = "retry-count";

    private StockAlertMessaging() {
    }
}
