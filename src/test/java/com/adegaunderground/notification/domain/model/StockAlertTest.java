package com.adegaunderground.notification.domain.model;

import com.adegaunderground.notification.domain.exception.InvalidStockAlertException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockAlertTest {

    private static final String EVENT_ID = "3f1c2a9e-8b7d-4c6e-9a1f-2b3c4d5e6f70";
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private static StockAlert alert(int current, int minimum, String occurredAt) {
        return StockAlert.of(EVENT_ID, 1, "Cerveja Heineken 350ml", current, minimum, occurredAt);
    }

    @Test
    void negativeStockIsCritical() {
        StockAlert alert = alert(-2, 10, "2026-10-25T20:00:00-03:00");
        assertThat(alert.severity()).isEqualTo(StockAlertSeverity.CRITICAL);
        assertThat(alert.severity().message()).isEqualTo("Estoque negativo, provável entrada não registrada");
    }

    @Test
    void zeroStockIsHigh() {
        assertThat(alert(0, 10, "2026-10-25T20:00:00-03:00").severity()).isEqualTo(StockAlertSeverity.HIGH);
    }

    @Test
    void stockAtOrBelowMinimumIsMedium() {
        assertThat(alert(10, 10, "2026-10-25T20:00:00-03:00").severity()).isEqualTo(StockAlertSeverity.MEDIUM);
        assertThat(alert(3, 10, "2026-10-25T20:00:00-03:00").severity()).isEqualTo(StockAlertSeverity.MEDIUM);
    }

    @Test
    void requiresAlertOnlyWhenAtOrBelowMinimum() {
        assertThat(alert(10, 10, "2026-10-25T20:00:00-03:00").requiresAlert()).isTrue();
        assertThat(alert(11, 10, "2026-10-25T20:00:00-03:00").requiresAlert()).isFalse();
    }

    @Test
    void referenceDateUsesSaoPauloCalendarDay() {
        // 01:30 UTC do dia 26 ainda é 22:30 do dia 25 em São Paulo.
        StockAlert alert = alert(1, 10, "2026-10-26T01:30:00Z");
        assertThat(alert.referenceDate(SAO_PAULO)).isEqualTo(LocalDate.of(2026, 10, 25));
    }

    @Test
    void rejectsInvalidEventId() {
        assertThatThrownBy(() -> StockAlert.of("nao-e-uuid", 1, "X", 1, 1, "2026-10-25T20:00:00-03:00"))
                .isInstanceOf(InvalidStockAlertException.class);
    }

    @Test
    void rejectsMissingFields() {
        assertThatThrownBy(() -> StockAlert.of(EVENT_ID, null, "X", 1, 1, "2026-10-25T20:00:00-03:00"))
                .isInstanceOf(InvalidStockAlertException.class);
        assertThatThrownBy(() -> StockAlert.of(EVENT_ID, 1, " ", 1, 1, "2026-10-25T20:00:00-03:00"))
                .isInstanceOf(InvalidStockAlertException.class);
        assertThatThrownBy(() -> StockAlert.of(EVENT_ID, 1, "X", null, 1, "2026-10-25T20:00:00-03:00"))
                .isInstanceOf(InvalidStockAlertException.class);
    }

    @Test
    void rejectsDateWithoutOffset() {
        assertThatThrownBy(() -> StockAlert.of(EVENT_ID, 1, "X", 1, 1, "2026-10-25T20:00:00"))
                .isInstanceOf(InvalidStockAlertException.class);
    }
}
