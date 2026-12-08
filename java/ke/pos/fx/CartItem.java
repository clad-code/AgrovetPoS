package ke.pos.fx;

import javafx.beans.Observable;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import ke.pos.model.Product;

import java.math.BigDecimal;

/** One line in the cart with observable product and quantity. */
public final class CartItem {
    private final ObjectProperty<Product> product = new SimpleObjectProperty<>();
    private final IntegerProperty quantity = new SimpleIntegerProperty();

    public CartItem(Product product, int quantity) {
        this.product.set(product);
        this.quantity.set(quantity);
    }

    public Product getProduct() { return product.get(); }
    public void setProduct(Product p) { product.set(p); }
    public ObjectProperty<Product> productProperty() { return product; }

    public int getQuantity() { return quantity.get(); }
    public void setQuantity(int q) { quantity.set(q); }
    public IntegerProperty quantityProperty() { return quantity; }

    /** @return unit price times quantity */
    public BigDecimal lineTotal() {
        return getProduct().price().multiply(BigDecimal.valueOf(getQuantity()));
    }

    /** Properties whose changes must refresh the cart total (used as a list extractor). */
    Observable[] observables() {
        return new Observable[]{product, quantity};
    }
}
