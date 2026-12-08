package ke.pos.model;

import java.math.BigDecimal;

/** A priced line on a receipt (immutable). */
public record ReceiptLine(String productName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
}
