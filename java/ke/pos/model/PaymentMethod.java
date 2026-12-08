package ke.pos.model;

/** Supported ways to pay. */
public enum PaymentMethod {
    CASH("Cash"),
    MPESA("M-Pesa");

    private final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
