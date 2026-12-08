package ke.pos.model;

import ke.pos.util.Money;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Immutable record of a completed sale. All components are immutable types and the line list is
 * defensively copied, so a {@code Receipt} can be shared freely between threads.
 */
public record Receipt(long saleId, LocalDateTime time, String cashierName, PaymentMethod method,
                      String mpesaReference, List<ReceiptLine> lines, BigDecimal total,
                      BigDecimal amountPaid, BigDecimal change) {

    public Receipt {
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(cashierName, "cashierName");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(total, "total");
        Objects.requireNonNull(amountPaid, "amountPaid");
        Objects.requireNonNull(change, "change");
        lines = List.copyOf(lines); // immutable copy; also rejects null lines
    }

    /** @return number of units across all lines */
    public int itemCount() {
        return lines.stream().mapToInt(ReceiptLine::quantity).sum();
    }

    /** @return a fixed-width, human readable receipt */
    public String toText() {
        String bar = "=".repeat(40);
        StringBuilder sb = new StringBuilder();
        sb.append(bar).append('\n');
        sb.append(String.format("  KENYA POS - RECEIPT #%d%n", saleId));
        sb.append("  ").append(time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append('\n');
        sb.append("  Cashier: ").append(cashierName).append('\n');
        sb.append("-".repeat(40)).append('\n');
        for (ReceiptLine l : lines) {
            sb.append(l.productName()).append('\n');
            sb.append(String.format("  %d x %s%s%n", l.quantity(), Money.format(l.unitPrice()),
                    pad(Money.format(l.lineTotal()), 40 - 6 - String.valueOf(l.quantity()).length()
                            - Money.format(l.unitPrice()).length())));
        }
        sb.append("-".repeat(40)).append('\n');
        sb.append(row("TOTAL", Money.format(total)));
        if (method == PaymentMethod.CASH) {
            sb.append(row("Cash tendered", Money.format(amountPaid)));
            sb.append(row("Change", Money.format(change)));
        } else {
            sb.append(row("Paid via M-Pesa", Money.format(amountPaid)));
            sb.append(row("M-Pesa ref", mpesaReference == null ? "-" : mpesaReference));
        }
        sb.append(bar).append('\n');
        return sb.toString();
    }

    private static String row(String label, String value) {
        int gap = Math.max(1, 40 - label.length() - value.length());
        return label + " ".repeat(gap) + value + "\n";
    }

    private static String pad(String value, int width) {
        return " ".repeat(Math.max(1, width - value.length())) + value;
    }
}
