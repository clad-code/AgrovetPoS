package ke.pos.service;

/** Input validation shared by the UI layers. */
public final class Validators {
    private Validators() {
    }

    /**
     * Parses a quantity typed by the user.
     *
     * @param text      the typed text
     * @param available units that may still be added (stock minus what is already in the cart)
     * @return the quantity, a whole number between 1 and {@code available}
     * @throws IllegalArgumentException with a user-friendly message if the text is not a positive whole number
     *                                  or exceeds {@code available}
     */
    public static int parseQuantity(String text, int available) {
        String t = text == null ? "" : text.trim();
        if (!t.matches("\\d+")) {
            throw new IllegalArgumentException("Quantity must be a positive whole number.");
        }
        int qty;
        try {
            qty = Integer.parseInt(t);
        } catch (NumberFormatException tooBig) {
            throw new IllegalArgumentException("That quantity is too large.");
        }
        if (qty <= 0) {
            throw new IllegalArgumentException("Quantity must be at least 1.");
        }
        if (available <= 0) {
            throw new IllegalArgumentException("No more stock available for this product.");
        }
        if (qty > available) {
            throw new IllegalArgumentException("Only " + available + " in stock.");
        }
        return qty;
    }
}
