package ke.pos.rmi;

import ke.pos.model.DailySummary;

/** Outcome of a head-office sync attempt. An unreachable server is a normal result, not an exception. */
public record SyncResult(boolean serverReachable, int priceUpdatesApplied, int priceUpdatesSkipped,
                         DailySummary submitted, String message) {

    static SyncResult unavailable(String detail) {
        return new SyncResult(false, 0, 0, null,
                "Head office is unavailable (" + detail + "). Sales are not affected; try the sync again later.");
    }
}
