package ke.pos.rmi;

import java.io.Serializable;
import java.math.BigDecimal;

/** A price change published by head office. */
public record PriceUpdate(String sku, BigDecimal newPrice) implements Serializable {
}
