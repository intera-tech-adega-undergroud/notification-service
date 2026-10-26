package com.adegaunderground.notification.adapter.out.template;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.application.port.out.TemplateRendererPort;
import com.adegaunderground.notification.domain.model.StockAlert;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Renderiza o e-mail de alerta (SRP: só monta o conteúdo, não envia).
 */
public class HtmlStockAlertTemplateRenderer implements TemplateRendererPort {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ZoneId businessZone;

    public HtmlStockAlertTemplateRenderer(ZoneId businessZone) {
        this.businessZone = businessZone;
    }

    @Override
    public EmailMessage renderStockAlert(StockAlert alert, StockAlertSeverity severity) {
        String subject = "[%s] %s: %s".formatted(
                label(severity), severity.message(), alert.productName());

        String occurredAt = alert.occurredAt().atZoneSameInstant(businessZone).format(DATE_TIME);

        String body = """
                <html>
                  <body style="font-family: Arial, sans-serif; color: #222;">
                    <h2 style="color: %s; margin-bottom: 4px;">%s</h2>
                    <p style="margin-top: 0;">Alerta de estoque da Adega Underground.</p>
                    <table cellpadding="6" style="border-collapse: collapse;">
                      <tr><td><b>Produto</b></td><td>%s (ID %d)</td></tr>
                      <tr><td><b>Saldo atual</b></td><td>%d</td></tr>
                      <tr><td><b>Estoque mínimo</b></td><td>%d</td></tr>
                      <tr><td><b>Gravidade</b></td><td>%s</td></tr>
                      <tr><td><b>Ocorrido em</b></td><td>%s</td></tr>
                    </table>
                    <p style="font-size: 12px; color: #777;">
                      Você recebe no máximo um alerta por produto por dia. Evento %s.
                    </p>
                  </body>
                </html>
                """.formatted(
                color(severity),
                escape(severity.message()),
                escape(alert.productName()),
                alert.productId(),
                alert.currentQuantity(),
                alert.minimumQuantity(),
                label(severity),
                occurredAt,
                alert.eventId());

        return new EmailMessage(subject, body);
    }

    private static String label(StockAlertSeverity severity) {
        return switch (severity) {
            case CRITICAL -> "CRÍTICO";
            case HIGH -> "ALTO";
            case MEDIUM -> "MÉDIO";
        };
    }

    private static String color(StockAlertSeverity severity) {
        return switch (severity) {
            case CRITICAL -> "#b00020";
            case HIGH -> "#d35400";
            case MEDIUM -> "#b7950b";
        };
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '&' -> out.append("&amp;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
