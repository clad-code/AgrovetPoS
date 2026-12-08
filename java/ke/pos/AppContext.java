package ke.pos;

import ke.pos.dao.ProductDao;
import ke.pos.dao.SalesDao;
import ke.pos.dao.UserDao;
import ke.pos.db.DbConfig;
import ke.pos.db.Schema;
import ke.pos.model.User;
import ke.pos.rmi.HeadOfficeClient;
import ke.pos.service.AuthService;
import ke.pos.service.CheckoutService;
import ke.pos.service.LoginThrottle;
import ke.pos.service.ProductAdminService;
import ke.pos.service.UserAdminService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Wires DAOs and services together; shared by the JavaFX POS, the Swing back office and the demo. */
public final class AppContext {
    private final ProductDao products;
    private final SalesDao sales;
    private final AuthService auth;
    private final CheckoutService checkout;
    private final ProductAdminService productAdmin;
    private final UserAdminService userAdmin;
    private final HeadOfficeClient headOffice;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "pos-worker");
        t.setDaemon(true);
        return t;
    });
    private volatile User currentUser;

    private AppContext(DbConfig db) {
        UserDao users = new UserDao(db);
        this.products = new ProductDao(db);
        this.sales = new SalesDao(db);
        this.auth = new AuthService(users, new LoginThrottle());
        this.checkout = new CheckoutService(sales);
        this.productAdmin = new ProductAdminService(products);
        this.userAdmin = new UserAdminService(users);
        this.headOffice = HeadOfficeClient.fromSystemProperties(products, sales);
    }

    /** Loads db.properties, creates and seeds the schema, and returns a ready context. */
    public static AppContext create() {
        return create(DbConfig.load());
    }

    /** Same as {@link #create()} but with explicit connection settings. */
    public static AppContext create(DbConfig db) {
        Schema.init(db);
        return new AppContext(db);
    }

    public ProductDao products() { return products; }
    public SalesDao sales() { return sales; }
    public AuthService auth() { return auth; }
    public CheckoutService checkout() { return checkout; }
    public ProductAdminService productAdmin() { return productAdmin; }
    public UserAdminService userAdmin() { return userAdmin; }
    public HeadOfficeClient headOffice() { return headOffice; }
    public ExecutorService executor() { return executor; }
    public User currentUser() { return currentUser; }
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** Stops background workers. */
    public void shutdown() {
        executor.shutdownNow();
    }
}
