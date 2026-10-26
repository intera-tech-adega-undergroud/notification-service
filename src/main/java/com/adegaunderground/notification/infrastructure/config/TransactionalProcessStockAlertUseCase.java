package com.adegaunderground.notification.infrastructure.config;

import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;
import com.adegaunderground.notification.application.port.in.ProcessStockAlertUseCase;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Decorator: envolve o caso de uso em uma transação sem colocar anotações Spring na camada de aplicação.
 * A reserva (INSERT) e o envio do e-mail acontecem na mesma transação; se o envio falhar, a reserva é desfeita.
 */
public class TransactionalProcessStockAlertUseCase implements ProcessStockAlertUseCase {

    private final ProcessStockAlertUseCase delegate;
    private final TransactionTemplate transactionTemplate;

    public TransactionalProcessStockAlertUseCase(ProcessStockAlertUseCase delegate,
                                                 TransactionTemplate transactionTemplate) {
        this.delegate = delegate;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public ProcessStockAlertResult process(ProcessStockAlertCommand command) {
        return transactionTemplate.execute(status -> delegate.process(command));
    }
}
