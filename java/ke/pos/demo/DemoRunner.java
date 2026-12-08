package ke.pos.demo;

import ke.pos.AppContext;
import ke.pos.dao.InsufficientStockException;
import ke.pos.db.DbConfig;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Product;
import ke.pos.model.Receipt;
import ke.pos.model.SaleLine;
import ke.pos.model.User;
import ke.pos.payment.InvalidPaymentException;
import ke.pos.rmi.HeadOfficeServiceImpl;
import ke.pos.rmi.RmiServer;
import ke.pos.rmi.SyncResult;
import ke.pos.service.AuthService;
import ke.pos.service.PermissionDeniedException;

import java.math.BigDecimal;
import java.rmi.registry.Registry;
import java.time.LocalDate;
import java.util.List;

/**
 * Console walk-through of the whole back end against a throw-away in-memory database:
 * login lock-out, cash sale, M-Pesa sale, stock rollback, role checks and RMI sync (with the server
 * going down). Run with: {@code mvn compile exec:java -Dexec.mainClass=ke.pos.demo.DemoRunner}
 */
public final class DemoRunner {
    private static final int RMI_PORT = 11099; // not 1099, so the demo never clashes with a real server

    private DemoRunner() {
    }

    public static void main(String[] args) throws Exception {
        DbConfig db = DbConfig.of("jdbc:h2:mem:demo;DB_CLOSE_DELAY=-1", "sa", "", "org.h2.Driver");
        System.setProperty("pos.rmi.port", String.valueOf(RMI_PORT)); // before the context builds its RMI client
        AppContext ctx = AppContext.create(db);

        heading("1. Seed data");
        System.out.println(ctx.products().count() + " products seeded; sample: " + ctx.products().search("water"));

        heading("2. Login: BCrypt check and 30 second lock-out after 3 failures");
        User cashier = ctx.auth().login("cashier", "Cash@123");
        System.out.println("Signed in as " + cashier);
        for (int i = 1; i <= 4; i++) {
            try {
                ctx.auth().login("cashier", "wrong-password");
            } catch (AuthService.BadCredentialsException e) {
                System.out.println("Attempt " + i + ": rejected, attempts left " + e.getAttemptsLeft());
            } catch (AuthService.LockedException e) {
                System.out.println("Attempt " + i + ": LOCKED for " + e.getSeconds() + " s");
            }
        }
        try {
            ctx.auth().login("cashier", "Cash@123");
        } catch (AuthService.LockedException e) {
            System.out.println("Even the right password is refused while locked (" + e.getSeconds() + " s left)");
        }
        User supervisor = ctx.auth().login("supervisor", "Super@123");

        Product water = one(ctx, "BEV-001");
        Product bread = one(ctx, "BAK-001");
        Product butter = one(ctx, "DAI-004");

        heading("3. Cash sale (2 x water + 1 x bread, KES 500 tendered)");
        System.out.println("Stock before: water=" + water.stock() + ", bread=" + bread.stock());
        Receipt cash = ctx.checkout().checkout(cashier,
                List.of(new SaleLine(water.id(), 2), new SaleLine(bread.id(), 1)),
                PaymentMethod.CASH, new BigDecimal("500"), null);
        System.out.println(cash.toText());
        System.out.println("Stock after:  water=" + one(ctx, "BEV-001").stock() + ", bread=" + one(ctx, "BAK-001").stock());

        heading("4. M-Pesa sale");
        try {
            ctx.checkout().checkout(cashier, List.of(new SaleLine(water.id(), 1)), PaymentMethod.MPESA, null, "SHORT");
        } catch (InvalidPaymentException e) {
            System.out.println("Bad reference rejected: " + e.getMessage());
        }
        Receipt mpesa = ctx.checkout().checkout(cashier, List.of(new SaleLine(bread.id(), 2)),
                PaymentMethod.MPESA, null, "qgh7a1b2c3");
        System.out.println(mpesa.toText());

        heading("5. Stock rollback");
        int salesBefore = ctx.sales().countSales();
        int waterBefore = one(ctx, "BEV-001").stock();
        System.out.println("Cart: 1 x water (fine) + 50 x butter (only " + butter.stock() + " in stock)");
        try {
            ctx.checkout().checkout(cashier,
                    List.of(new SaleLine(water.id(), 1), new SaleLine(butter.id(), 50)),
                    PaymentMethod.CASH, new BigDecimal("100000"), null);
        } catch (InsufficientStockException e) {
            System.out.println("Rejected: " + e.getMessage());
        }
        System.out.println("Water stock " + waterBefore + " -> " + one(ctx, "BEV-001").stock() + " (unchanged), sales "
                + salesBefore + " -> " + ctx.sales().countSales() + " (unchanged)");
        try {
            ctx.checkout().checkout(cashier, List.of(new SaleLine(water.id(), 1)),
                    PaymentMethod.CASH, new BigDecimal("5"), null);
        } catch (InvalidPaymentException e) {
            System.out.println("Short cash rejected after stock was reserved: " + e.getMessage());
        }
        System.out.println("Water stock still " + one(ctx, "BEV-001").stock() + " (rolled back)");

        heading("6. Roles");
        try {
            ctx.productAdmin().delete(supervisor, water.id());
        } catch (PermissionDeniedException e) {
            System.out.println("Supervisor cannot delete: " + e.getMessage());
        }
        try {
            ctx.headOffice().sync(cashier, LocalDate.now());
        } catch (PermissionDeniedException e) {
            System.out.println("Cashier cannot sync: " + e.getMessage());
        }

        heading("7. RMI sync, then the server goes away");
        HeadOfficeServiceImpl impl = new HeadOfficeServiceImpl();
        impl.publishPriceUpdate("BEV-002", new BigDecimal("65.00"));
        Registry registry = RmiServer.start(RMI_PORT, impl);
        SyncResult ok = ctx.headOffice().sync(supervisor, LocalDate.now());
        System.out.println("Reachable=" + ok.serverReachable() + ", prices applied=" + ok.priceUpdatesApplied()
                + ", " + ok.message());
        System.out.println("Soda price now " + one(ctx, "BEV-002").price());
        RmiServer.stop(registry, impl);
        SyncResult down = ctx.headOffice().sync(supervisor, LocalDate.now());
        System.out.println(down.message());
        Receipt after = ctx.checkout().checkout(cashier, List.of(new SaleLine(water.id(), 1)),
                PaymentMethod.CASH, new BigDecimal("100"), null);
        System.out.println("Sales still work with the server down: receipt #" + after.saleId());

        heading("8. Daily summary");
        System.out.println(ctx.sales().summarize(LocalDate.now()));
        ctx.shutdown();
        System.exit(0); // RMI threads may keep the JVM alive
    }

    private static Product one(AppContext ctx, String sku) {
        return ctx.products().search(sku).get(0);
    }

    private static void heading(String text) {
        System.out.println("\n=== " + text + " ===");
    }
}
