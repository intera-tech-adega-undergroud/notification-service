package com.adegaunderground.notification.application.port.in;

import com.adegaunderground.notification.application.dto.ProcessStockAlertCommand;
import com.adegaunderground.notification.application.dto.ProcessStockAlertResult;

public interface ProcessStockAlertUseCase {

    ProcessStockAlertResult process(ProcessStockAlertCommand command);
}
