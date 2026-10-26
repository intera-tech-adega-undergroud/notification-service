package com.adegaunderground.notification.application.port.out;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.domain.model.StockAlert;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;

public interface TemplateRendererPort {

    EmailMessage renderStockAlert(StockAlert alert, StockAlertSeverity severity);
}
