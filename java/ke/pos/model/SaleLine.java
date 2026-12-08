package ke.pos.model;

/** One requested line of a sale: which product and how many units. */
public record SaleLine(long productId, int quantity) {
    public SaleLine {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }
}
