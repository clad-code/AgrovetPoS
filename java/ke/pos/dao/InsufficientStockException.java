package ke.pos.dao;

/** Thrown inside a sale transaction when a product does not have enough stock; the sale is rolled back. */
public class InsufficientStockException extends RuntimeException {
    private final String productName;
    private final int requested;
    private final int available;

    /**
     * @param productName name of the product that is short
     * @param requested   units requested
     * @param available   units in stock
     */
    public InsufficientStockException(String productName, int requested, int available) {
        super("Insufficient stock for '" + productName + "': requested " + requested + ", available " + available);
        this.productName = productName;
        this.requested = requested;
        this.available = available;
    }

    /** @return name of the product that is short */
    public String getProductName() { return productName; }
    /** @return units requested */
    public int getRequested() { return requested; }
    /** @return units in stock */
    public int getAvailable() { return available; }
}
