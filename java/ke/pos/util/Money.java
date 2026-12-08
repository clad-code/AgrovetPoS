package ke.pos.util;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Formatting helpers for Kenyan shilling amounts. */
public final class Money {
    private Money() {
    }

    /** @return e.g. {@code KES 1,250.50} */
    public static String format(BigDecimal amount) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return "KES " + df.format(amount);
    }
}
