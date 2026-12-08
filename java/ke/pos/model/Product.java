package ke.pos.model;

import java.math.BigDecimal;

/** A sellable product. Use {@code id == 0} for a product that has not been saved yet. */
public record Product(long id, String sku, String name, String category, BigDecimal price, int stock) {

    /** Stock at or below this level is shown in red. */
    public static final int LOW_STOCK_THRESHOLD = 10;

    /** @return true when the remaining stock is at or below {@link #LOW_STOCK_THRESHOLD} */
    public boolean isLowStock() {
        return stock <= LOW_STOCK_THRESHOLD;
    }
}
