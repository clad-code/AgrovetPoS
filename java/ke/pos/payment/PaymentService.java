package ke.pos.payment;

import ke.pos.util.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure payment rules: cash change and M-Pesa reference validation. */
public final class PaymentService {
    /** M-Pesa transaction codes are 10 characters, for example {@code QGH7A1B2C3}. */
    public static final int MPESA_REFERENCE_LENGTH = 10;

    private static final Pattern MPESA_PATTERN = Pattern.compile("[A-Z0-9]{" + MPESA_REFERENCE_LENGTH + "}");

    private PaymentService() {
    }

    /**
     * Calculates the change due on a cash sale.
     *
     * @param total    amount owed (must be greater than zero)
     * @param tendered cash handed over
     * @return {@code tendered - total}, scaled to 2 decimals
     * @throws InvalidPaymentException if the total is not positive, nothing was tendered or it is too little
     */
    public static BigDecimal cashChange(BigDecimal total, BigDecimal tendered) {
        if (total == null || total.signum() <= 0) {
            throw new InvalidPaymentException("The sale total must be greater than zero.");
        }
        if (tendered == null) {
            throw new InvalidPaymentException("Enter the cash amount tendered.");
        }
        if (tendered.compareTo(total) < 0) {
            throw new InvalidPaymentException("Cash tendered (" + Money.format(tendered)
                    + ") is less than the total (" + Money.format(total) + ").");
        }
        return tendered.subtract(total).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Checks whether the text is a valid M-Pesa reference (10 letters/digits, case-insensitive).
     *
     * @param reference text typed by the cashier
     * @return true if valid
     */
    public static boolean isValidMpesaReference(String reference) {
        return reference != null && MPESA_PATTERN.matcher(reference.trim().toUpperCase(Locale.ROOT)).matches();
    }

    /**
     * Validates and normalises (trim + upper-case) an M-Pesa reference.
     *
     * @param reference text typed by the cashier
     * @return the normalised reference
     * @throws InvalidPaymentException if blank, not 10 characters long, or not alphanumeric
     */
    public static String normaliseMpesaReference(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new InvalidPaymentException("Enter the M-Pesa transaction reference.");
        }
        String n = reference.trim().toUpperCase(Locale.ROOT);
        if (n.length() != MPESA_REFERENCE_LENGTH) {
            throw new InvalidPaymentException("The M-Pesa reference must be exactly " + MPESA_REFERENCE_LENGTH
                    + " characters (got " + n.length() + ").");
        }
        if (!MPESA_PATTERN.matcher(n).matches()) {
            throw new InvalidPaymentException("The M-Pesa reference may contain only letters and digits.");
        }
        return n;
    }
}
