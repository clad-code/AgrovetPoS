package ke.pos.rmi;

import ke.pos.dao.ProductDao;
import ke.pos.dao.SalesDao;
import ke.pos.model.DailySummary;
import ke.pos.model.Permission;
import ke.pos.model.User;
import ke.pos.service.Permissions;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.LocalDate;
import java.util.List;

/** Branch-side RMI client: pulls price updates into the local database and submits the daily total. */
public class HeadOfficeClient {
    private final ProductDao products;
    private final SalesDao sales;
    private final String host;
    private final int port;
    private final String branchId;

    public HeadOfficeClient(ProductDao products, SalesDao sales, String host, int port, String branchId) {
        this.products = products;
        this.sales = sales;
        this.host = host;
        this.port = port;
        this.branchId = branchId;
    }

    /** Builds a client from system properties pos.rmi.host, pos.rmi.port and pos.branch. */
    public static HeadOfficeClient fromSystemProperties(ProductDao products, SalesDao sales) {
        return new HeadOfficeClient(products, sales, System.getProperty("pos.rmi.host", "localhost"),
                Integer.getInteger("pos.rmi.port", HeadOfficeService.DEFAULT_PORT),
                System.getProperty("pos.branch", "BRANCH-01"));
    }

    /**
     * Synchronises with head office. Intended to run on a background thread (a JavaFX {@code Task}).
     * Price updates are applied through {@link ProductDao}; then the daily total is submitted.
     * If the server cannot be reached the result says so and nothing is thrown, so selling continues.
     *
     * @param user the signed-in user (needs {@link Permission#SYNC}: SUPERVISOR or ADMIN)
     * @param day  the trading day to report
     * @return the outcome
     * @throws ke.pos.service.PermissionDeniedException if the user may not sync
     * @throws ke.pos.dao.DaoException if the local database fails
     */
    public SyncResult sync(User user, LocalDate day) {
        Permissions.require(user, Permission.SYNC);
        HeadOfficeService service;
        try {
            Registry registry = LocateRegistry.getRegistry(host, port);
            service = (HeadOfficeService) registry.lookup(HeadOfficeService.NAME);
            service.ping();
        } catch (RemoteException | NotBoundException e) {
            return SyncResult.unavailable(rootMessage(e));
        }
        try {
            List<PriceUpdate> updates = service.fetchPriceUpdates();
            int applied = 0;
            int skipped = 0;
            for (PriceUpdate u : updates) {
                if (products.updatePriceBySku(u.sku(), u.newPrice()) > 0) {
                    applied++;
                } else {
                    skipped++;
                }
            }
            DailySummary summary = sales.summarize(day);
            String ack = service.submitDailyTotal(branchId, summary);
            return new SyncResult(true, applied, skipped, summary, ack);
        } catch (RemoteException e) {
            return SyncResult.unavailable(rootMessage(e));
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null) {
            r = r.getCause();
        }
        return r.getMessage() == null ? r.getClass().getSimpleName() : r.getMessage();
    }
}
