package com.adegaunderground.notification.adapter.out.template;

import com.adegaunderground.notification.application.dto.EmailMessage;
import com.adegaunderground.notification.domain.model.StockAlert;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlStockAlertTemplateRendererTest {

    private final HtmlStockAlertTemplateRenderer renderer =
            new HtmlStockAlertTemplateRenderer(ZoneId.of("America/Sao_Paulo"));

    @Test
    void rendersSubjectAndBodyForCriticalAlert() {
        StockAlert alert = StockAlert.of("3f1c2a9e-8b7d-4c6e-9a1f-2b3c4d5e6f70", 3,
                "Vodka Smirnoff", -1, 4, "2026-10-26T01:30:00Z");

        EmailMessage email = renderer.renderStockAlert(alert, alert.severity());

        assertThat(email.subject())
                .isEqualTo("[CRÍTICO] Estoque negativo, provável entrada não registrada: Vodka Smirnoff");
        assertThat(email.htmlBody())
                .contains("Vodka Smirnoff (ID 3)")
                .contains("25/10/2026 22:30")
                .contains("<td>-1</td>")
                .contains("<td>4</td>");
    }

    @Test
    void escapesHtmlInProductName() {
        StockAlert alert = StockAlert.of("3f1c2a9e-8b7d-4c6e-9a1f-2b3c4d5e6f70", 3,
                "<b>Gelo</b> & Cia", 0, 4, "2026-10-25T20:00:00-03:00");

        EmailMessage email = renderer.renderStockAlert(alert, alert.severity());

        assertThat(email.htmlBody())
                .contains("&lt;b&gt;Gelo&lt;/b&gt; &amp; Cia")
                .doesNotContain("<b>Gelo</b>");
    }
}
