package ke.pos.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Totals for one trading day. Serializable so it can be sent to head office over RMI. */
public record DailySummary(LocalDate date, int saleCount, BigDecimal total,
                           BigDecimal cashTotal, BigDecimal mpesaTotal) implements Serializable {
}
