package ke.pos.fx;

import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import ke.pos.AppContext;
import ke.pos.dao.DaoException;
import ke.pos.dao.InsufficientStockException;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Permission;
import ke.pos.model.Product;
import ke.pos.model.Receipt;
import ke.pos.model.SaleLine;
import ke.pos.model.User;
import ke.pos.payment.InvalidPaymentException;
import ke.pos.rmi.SyncResult;
import ke.pos.service.PermissionDeniedException;
import ke.pos.service.Permissions;
import ke.pos.swing.BackOfficeFrame;
import ke.pos.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Main POS screen. Search, checkout and head-office sync run in JavaFX {@link Task}s on a worker thread
 * with a ProgressIndicator; database errors are shown in Alert dialogs.
 */
public class PosController {
    @FXML private Label userLabel;
    @FXML private Button backOfficeButton;
    @FXML private Button syncButton;
    @FXML private TextField searchField;
    @FXML private Button searchButton;
    @FXML private ProgressIndicator progress;

    @FXML private TableView<Product> productTable;
    @FXML private TableColumn<Product, String> pNameCol;
    @FXML private TableColumn<Product, String> pCategoryCol;
    @FXML private TableColumn<Product, String> pPriceCol;
    @FXML private TableColumn<Product, String> pStockCol;
    @FXML private TextField qtyField;
    @FXML private Button addButton;
    @FXML private Label qtyError;

    @FXML private TableView<CartItem> cartTable;
    @FXML private TableColumn<CartItem, String> cNameCol;
    @FXML private TableColumn<CartItem, String> cQtyCol;
    @FXML private TableColumn<CartItem, String> cPriceCol;
    @FXML private TableColumn<CartItem, String> cTotalCol;

    @FXML private Label totalLabel;
    @FXML private ComboBox<PaymentMethod> paymentBox;
    @FXML private TextField tenderedField;
    @FXML private TextField mpesaField;
    @FXML private Label changeLabel;
    @FXML private Button checkoutButton;

    private final PosViewModel vm = new PosViewModel();
    private AppContext ctx;
    private User user;

    @FXML
    private void initialize() {
        ctx = Navigator.context();
        user = ctx.currentUser();
        userLabel.setText("Signed in: " + user.fullName() + " (" + user.role() + ")");

        // product table
        pNameCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().name()));
        pCategoryCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().category()));
        pPriceCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(Money.format(d.getValue().price())));
        pStockCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(String.valueOf(d.getValue().stock())));
        productTable.setItems(vm.getProducts());
        productTable.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                setStyle(!empty && item != null && item.isLowStock() ? "-fx-text-fill: #c62828;" : "");
            }
        });

        // cart table
        cNameCol.setCellValueFactory(d -> {
            CartItem item = d.getValue();
            return Bindings.createStringBinding(() -> item.getProduct().name(), item.productProperty());
        });
        cQtyCol.setCellValueFactory(d -> d.getValue().quantityProperty().asString());
        cPriceCol.setCellValueFactory(d -> {
            CartItem item = d.getValue();
            return Bindings.createStringBinding(() -> Money.format(item.getProduct().price()), item.productProperty());
        });
        cTotalCol.setCellValueFactory(d -> {
            CartItem item = d.getValue();
            return Bindings.createStringBinding(() -> Money.format(item.lineTotal()),
                    item.productProperty(), item.quantityProperty());
        });
        cartTable.setItems(vm.getCart());

        // bindings to the view model
        totalLabel.textProperty().bind(vm.totalTextBinding());
        changeLabel.textProperty().bind(vm.changeTextBinding());
        checkoutButton.disableProperty().bind(vm.checkoutDisabledBinding());
        progress.visibleProperty().bind(vm.busyProperty().or(vm.syncingProperty()));
        searchButton.disableProperty().bind(vm.busyProperty());
        addButton.disableProperty().bind(vm.busyProperty());
        syncButton.disableProperty().bind(vm.syncingProperty());

        paymentBox.setItems(FXCollections.observableArrayList(PaymentMethod.values()));
        paymentBox.valueProperty().bindBidirectional(vm.paymentMethodProperty());
        tenderedField.textProperty().bindBidirectional(vm.tenderedTextProperty());
        mpesaField.textProperty().bindBidirectional(vm.mpesaReferenceProperty());
        mpesaField.setTextFormatter(new TextFormatter<String>(change -> {
            change.setText(change.getText().toUpperCase());
            return change;
        }));
        BooleanBinding cash = vm.paymentMethodProperty().isEqualTo(PaymentMethod.CASH);
        tenderedField.visibleProperty().bind(cash);
        tenderedField.managedProperty().bind(cash);
        changeLabel.visibleProperty().bind(cash);
        changeLabel.managedProperty().bind(cash);
        mpesaField.visibleProperty().bind(cash.not());
        mpesaField.managedProperty().bind(cash.not());

        // role-based visibility
        boolean canBackOffice = user.role().has(Permission.ACCESS_BACK_OFFICE);
        backOfficeButton.setVisible(canBackOffice);
        backOfficeButton.setManaged(canBackOffice);
        boolean canSync = user.role().has(Permission.SYNC);
        syncButton.setVisible(canSync);
        syncButton.setManaged(canSync);

        loadProducts("");
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void onSearch() {
        if (searchButton.isDisabled()) {
            return;
        }
        loadProducts(searchField.getText());
    }

    private void loadProducts(String term) {
        Task<List<Product>> task = new Task<>() {
            @Override
            protected List<Product> call() {
                return ctx.products().search(term);
            }
        };
        runTask(task, vm.busyProperty(), "Could not load products", vm::setProducts, null);
    }

    @FXML
    private void onAddToCart() {
        qtyError.setText("");
        Product selected = productTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            qtyError.setText("Select a product first.");
            return;
        }
        try {
            vm.addToCart(selected, qtyField.getText());
            qtyField.setText("1");
        } catch (IllegalArgumentException e) {
            qtyError.setText(e.getMessage());
        }
    }

    @FXML
    private void onRemoveFromCart() {
        CartItem selected = cartTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            vm.removeFromCart(selected);
        }
    }

    @FXML
    private void onClearCart() {
        vm.clearCart();
    }

    @FXML
    private void onCheckout() {
        if (checkoutButton.isDisabled()) {
            return;
        }
        // snapshot UI state on the FX thread; the Task only touches these immutable values
        List<SaleLine> lines = vm.snapshotLines();
        PaymentMethod method = vm.getPaymentMethod();
        BigDecimal tendered = vm.tenderedAmount();
        String reference = vm.getMpesaReference();

        Task<Receipt> task = new Task<>() {
            @Override
            protected Receipt call() {
                return ctx.checkout().checkout(user, lines, method, tendered, reference);
            }
        };
        runTask(task, vm.busyProperty(), "Checkout failed", receipt -> {
            vm.clearCart();
            vm.tenderedTextProperty().set("");
            vm.mpesaReferenceProperty().set("");
            showReceipt(receipt);
            loadProducts(searchField.getText());
        }, () -> loadProducts(searchField.getText())); // refresh stock after a rolled-back sale
    }

    @FXML
    private void onSync() {
        Set<Long> cartIds = vm.cartProductIds();
        Task<SyncOutcome> task = new Task<>() {
            @Override
            protected SyncOutcome call() {
                SyncResult result = ctx.headOffice().sync(user, LocalDate.now());
                List<Product> fresh = result.serverReachable() ? ctx.products().findByIds(cartIds) : List.of();
                return new SyncOutcome(result, fresh);
            }
        };
        runTask(task, vm.syncingProperty(), "Sync failed", outcome -> {
            SyncResult r = outcome.result();
            if (r.serverReachable()) {
                vm.refreshCartPrices(outcome.freshCartProducts());
                loadProducts(searchField.getText());
                info("Sync complete", "Price updates applied: " + r.priceUpdatesApplied()
                        + " (skipped: " + r.priceUpdatesSkipped() + ")\n" + r.message());
            } else {
                Alert a = new Alert(Alert.AlertType.WARNING, r.message(), ButtonType.OK);
                a.setHeaderText("Head office unavailable");
                a.showAndWait();
            }
        }, null);
    }

    private record SyncOutcome(SyncResult result, List<Product> freshCartProducts) {
    }

    @FXML
    private void onBackOffice() {
        try {
            Permissions.require(user, Permission.ACCESS_BACK_OFFICE);
            BackOfficeFrame.open(ctx, user); // schedules the JFrame on the Swing EDT
        } catch (PermissionDeniedException e) {
            showError("Not permitted", e);
        }
    }

    @FXML
    private void onLogout() {
        ctx.setCurrentUser(null);
        Navigator.showLogin();
    }

    // ------------------------------------------------------------------ helpers

    /** Runs a task on the worker pool, toggling a busy flag and routing failures to an Alert. */
    private <T> void runTask(Task<T> task, BooleanProperty flag, String errorHeader,
                             Consumer<T> onSuccess, Runnable afterFailure) {
        flag.set(true);
        task.setOnSucceeded(e -> {
            flag.set(false);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(e -> {
            flag.set(false);
            showError(errorHeader, task.getException());
            if (afterFailure != null) {
                afterFailure.run();
            }
        });
        task.setOnCancelled(e -> flag.set(false));
        ctx.executor().execute(task);
    }

    private void showError(String defaultHeader, Throwable ex) {
        String header = defaultHeader;
        if (ex instanceof InsufficientStockException) {
            header = "Not enough stock - the sale was rolled back";
        } else if (ex instanceof InvalidPaymentException) {
            header = "Payment problem - the sale was rolled back";
        } else if (ex instanceof DaoException) {
            header = "Database error";
        } else if (ex instanceof PermissionDeniedException) {
            header = "Not permitted";
        }
        String message = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setHeaderText(header);
        alert.showAndWait();
    }

    private void showReceipt(Receipt receipt) {
        TextArea area = new TextArea(receipt.toText());
        area.setEditable(false);
        area.setStyle("-fx-font-family: 'monospaced';");
        area.setPrefColumnCount(44);
        area.setPrefRowCount(Math.min(24, receipt.lines().size() * 2 + 10));
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setHeaderText("Sale completed");
        alert.getDialogPane().setContent(area);
        alert.showAndWait();
    }

    private void info(String header, String text) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        alert.setHeaderText(header);
        alert.showAndWait();
    }
}
