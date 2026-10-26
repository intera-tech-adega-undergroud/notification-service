package com.adegaunderground.notification.adapter.out.persistence;

import com.adegaunderground.notification.application.port.out.StockAlertRegistryPort;
import com.adegaunderground.notification.domain.model.StockAlert;
import com.adegaunderground.notification.domain.model.StockAlertSeverity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;

/**
 * Trava pessimista no banco (decisão D5).
 *
 * O INSERT acontece dentro da transação que envia o e-mail. Uma segunda transação com a mesma chave
 * (product_id, reference_date) fica bloqueada no INSERT até a primeira terminar:
 *  - commit da primeira  -> a segunda recebe chave duplicada e não envia;
 *  - rollback da primeira (envio falhou) -> a segunda insere e envia.
 */
@Repository
public class JdbcStockAlertRegistryAdapter implements StockAlertRegistryPort {

    private static final Logger log = LoggerFactory.getLogger(JdbcStockAlertRegistryAdapter.class);

    private static final String INSERT_SQL = """
            INSERT INTO notification_stock_alert_sent (product_id, reference_date, event_id, severity)
            VALUES (?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcStockAlertRegistryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean tryRegister(StockAlert alert, LocalDate referenceDate, StockAlertSeverity severity) {
        try {
            jdbcTemplate.update(INSERT_SQL,
                    alert.productId(),
                    Date.valueOf(referenceDate),
                    alert.eventId().toString(),
                    severity.name());
            return true;
        } catch (DuplicateKeyException e) {
            log.info("stock_alert_already_registered eventId={} productId={} referenceDate={}",
                    alert.eventId(), alert.productId(), referenceDate);
            return false;
        }
    }
}
