package ke.pos.rmi;

import ke.pos.model.DailySummary;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/** Remote contract between a branch POS and head office. */
public interface HeadOfficeService extends Remote {
    /** Name the service is bound under in the RMI registry. */
    String NAME = "HeadOfficeService";
    /** Default registry port. */
    int DEFAULT_PORT = 1099;

    /**
     * Returns the price changes head office wants applied.
     *
     * @return pending price updates (possibly empty)
     * @throws RemoteException on communication failure
     */
    List<PriceUpdate> fetchPriceUpdates() throws RemoteException;

    /**
     * Submits a branch's daily total.
     *
     * @param branchId branch identifier
     * @param summary  the day's totals
     * @return an acknowledgement message
     * @throws RemoteException on communication failure
     */
    String submitDailyTotal(String branchId, DailySummary summary) throws RemoteException;

    /**
     * Liveness check.
     *
     * @return "pong"
     * @throws RemoteException on communication failure
     */
    String ping() throws RemoteException;
}
