package com.adegaunderground.notification.application.port.out;

import com.adegaunderground.notification.domain.model.StockAlert;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;

import java.time.LocalDate;

/**
 * Controle de "1 alerta por produto por dia" e trava contra envio concorrente.
 */
public interface StockAlertRegistryPort {

    /**
     * Tenta reservar o alerta do produto no dia. Deve ser chamado dentro da transação que também
     * envia o e-mail: enquanto ela não termina, outra tentativa do mesmo produto e dia fica bloqueada.
     *
     * @return true se a reserva foi feita (pode enviar); false se já existe alerta neste dia
     */
    boolean tryRegister(StockAlert alert, LocalDate referenceDate, StockAlertSeverity severity);
}
