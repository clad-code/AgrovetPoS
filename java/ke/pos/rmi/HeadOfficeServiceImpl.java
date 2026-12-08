package ke.pos.rmi;

import ke.pos.model.DailySummary;
import ke.pos.util.Money;

import java.math.BigDecimal;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Head-office implementation: serves price updates and records the daily totals it receives. */
public class HeadOfficeServiceImpl extends UnicastRemoteObject implements HeadOfficeService {
    private final List<PriceUpdate> pendingUpdates = new CopyOnWriteArrayList<>();
    private final Map<String, DailySummary> receivedTotals = new ConcurrentHashMap<>();

    public HeadOfficeServiceImpl() throws RemoteException {
        super();
    }

    /** Queues a price change for branches to pick up. */
    public void publishPriceUpdate(String sku, BigDecimal newPrice) {
        pendingUpdates.removeIf(u -> u.sku().equals(sku));
        pendingUpdates.add(new PriceUpdate(sku, newPrice));
    }

    /** @return a snapshot of the daily totals received so far, keyed by "branch@date" */
    public Map<String, DailySummary> receivedTotals() {
        return Map.copyOf(receivedTotals);
    }

    @Override
    public List<PriceUpdate> fetchPriceUpdates() {
        return List.copyOf(pendingUpdates);
    }

    @Override
    public String submitDailyTotal(String branchId, DailySummary summary) {
        if (branchId == null || branchId.isBlank() || summary == null) {
            throw new IllegalArgumentException("branchId and summary are required");
        }
        receivedTotals.put(branchId + "@" + summary.date(), summary);
        return "Head office received " + Money.format(summary.total()) + " from " + branchId
                + " for " + summary.date() + " (" + summary.saleCount() + " sales)";
    }

    @Override
    public String ping() {
        return "pong";
    }
}
