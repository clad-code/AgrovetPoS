package ke.pos.fx;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Product;
import ke.pos.model.SaleLine;
import ke.pos.payment.PaymentService;
import ke.pos.service.Validators;
import ke.pos.util.Money;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** State of the POS screen: products, cart, total and checkout availability, all as observable properties. */
public final class PosViewModel {
    private final ObservableList<Product> products = FXCollections.observableArrayList();
    private final ObservableList<CartItem> cart = FXCollections.observableArrayList(CartItem::observables);

    private final ObjectProperty<PaymentMethod> paymentMethod = new SimpleObjectProperty<>(PaymentMethod.CASH);
    private final StringProperty tenderedText = new SimpleStringProperty("");
    private final StringProperty mpesaReference = new SimpleStringProperty("");
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    private final BooleanProperty syncing = new SimpleBooleanProperty(false);

    private final ObjectBinding<BigDecimal> total;
    private final StringBinding totalText;
    private final StringBinding changeText;
    private final BooleanBinding checkoutDisabled;

    public PosViewModel() {
        total = Bindings.createObjectBinding(this::computeTotal, cart);
        totalText = Bindings.createStringBinding(() -> Money.format(total.get()), total);
        changeText = Bindings.createStringBinding(this::computeChangeText, total, paymentMethod, tenderedText, cart);
        checkoutDisabled = Bindings.createBooleanBinding(this::computeCheckoutDisabled,
                busy, cart, total, paymentMethod, tenderedText, mpesaReference);
    }

    // ---------------------------------------------------------------- exposed state

    public ObservableList<Product> getProducts() { return products; }
    public ObservableList<CartItem> getCart() { return cart; }
    public ObjectProperty<PaymentMethod> paymentMethodProperty() { return paymentMethod; }
    public StringProperty tenderedTextProperty() { return tenderedText; }
    public StringProperty mpesaReferenceProperty() { return mpesaReference; }
    public BooleanProperty busyProperty() { return busy; }
    public BooleanProperty syncingProperty() { return syncing; }
    public ObjectBinding<BigDecimal> totalBinding() { return total; }
    public StringBinding totalTextBinding() { return totalText; }
    public StringBinding changeTextBinding() { return changeText; }
    public BooleanBinding checkoutDisabledBinding() { return checkoutDisabled; }

    public PaymentMethod getPaymentMethod() { return paymentMethod.get(); }
    public String getMpesaReference() { return mpesaReference.get(); }

    // ---------------------------------------------------------------- cart operations

    public void setProducts(List<Product> list) {
        products.setAll(list);
    }

    /**
     * Adds a product to the cart after validating the quantity text.
     *
     * @throws IllegalArgumentException with a user-friendly message if the quantity is not a positive whole
     *                                  number or exceeds the stock still available
     */
    public void addToCart(Product product, String quantityText) {
        CartItem existing = cart.stream().filter(i -> i.getProduct().id() == product.id()).findFirst().orElse(null);
        int already = existing == null ? 0 : existing.getQuantity();
        int qty = Validators.parseQuantity(quantityText, product.stock() - already);
        if (existing == null) {
            cart.add(new CartItem(product, qty));
        } else {
            existing.setQuantity(already + qty);
        }
    }

    public void removeFromCart(CartItem item) {
        cart.remove(item);
    }

    public void clearCart() {
        cart.clear();
    }

    /** @return an immutable snapshot of the cart for the checkout task (taken on the FX thread) */
    public List<SaleLine> snapshotLines() {
        return cart.stream().map(i -> new SaleLine(i.getProduct().id(), i.getQuantity())).toList();
    }

    public Set<Long> cartProductIds() {
        Set<Long> ids = new HashSet<>();
        cart.forEach(i -> ids.add(i.getProduct().id()));
        return ids;
    }

    /** Replaces the product data of cart lines with fresher copies (for example after a price sync). */
    public void refreshCartPrices(Collection<Product> fresh) {
        for (CartItem item : cart) {
            for (Product p : fresh) {
                if (p.id() == item.getProduct().id()) {
                    item.setProduct(p);
                }
            }
        }
    }

    /** @return the typed cash amount, or null if empty or not a valid KES amount */
    public BigDecimal tenderedAmount() {
        String t = tenderedText.get() == null ? "" : tenderedText.get().trim();
        return t.matches("\\d+(\\.\\d{1,2})?") ? new BigDecimal(t) : null;
    }

    // ---------------------------------------------------------------- computations

    private BigDecimal computeTotal() {
        return cart.stream().map(CartItem::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String computeChangeText() {
        BigDecimal tendered = tenderedAmount();
        BigDecimal due = total.get();
        if (paymentMethod.get() == PaymentMethod.CASH && tendered != null && due.signum() > 0
                && tendered.compareTo(due) >= 0) {
            return "Change: " + Money.format(PaymentService.cashChange(due, tendered));
        }
        return "";
    }

    private boolean computeCheckoutDisabled() {
        if (busy.get() || cart.isEmpty() || total.get().signum() <= 0) {
            return true;
        }
        if (paymentMethod.get() == PaymentMethod.MPESA) {
            return !PaymentService.isValidMpesaReference(mpesaReference.get());
        }
        BigDecimal tendered = tenderedAmount();
        return tendered == null || tendered.compareTo(total.get()) < 0;
    }
}
