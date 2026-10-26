package com.adegaunderground.notification.application.dto;

public enum ProcessStockAlertResult {

    /** Alerta enviado e registrado. */
    SENT,

    /** Já existe alerta deste produto hoje: nada é enviado. */
    ALREADY_SENT_TODAY,

    /** O saldo está acima do mínimo: não é um alerta. */
    IGNORED_ABOVE_MINIMUM
}
