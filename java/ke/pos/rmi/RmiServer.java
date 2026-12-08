package ke.pos.rmi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/**
 * Starts the head-office RMI service in a registry on port 1099 (override with -Dpos.rmi.port).
 * Console commands: {@code price <SKU> <amount>}, {@code totals}, {@code quit}.
 */
public final class RmiServer {
    private RmiServer() {
    }

    /** Creates a registry on the port and binds the service in it. */
    public static Registry start(int port, HeadOfficeServiceImpl impl) throws RemoteException {
        Registry registry = LocateRegistry.createRegistry(port);
        registry.rebind(HeadOfficeService.NAME, impl);
        return registry;
    }

    /** Unbinds and un-exports everything so clients see "server unavailable". */
    public static void stop(Registry registry, HeadOfficeServiceImpl impl) throws Exception {
        try {
            registry.unbind(HeadOfficeService.NAME);
        } catch (Exception ignored) {
            // already unbound
        }
        UnicastRemoteObject.unexportObject(impl, true);
        UnicastRemoteObject.unexportObject(registry, true);
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.getInteger("pos.rmi.port", HeadOfficeService.DEFAULT_PORT);
        HeadOfficeServiceImpl impl = new HeadOfficeServiceImpl();
        impl.publishPriceUpdate("BEV-002", new BigDecimal("65.00"));
        impl.publishPriceUpdate("GRO-003", new BigDecimal("360.00"));
        Registry registry = start(port, impl);
        System.out.println("Head office service bound as '" + HeadOfficeService.NAME + "' on port " + port);
        System.out.println("Pending demo updates: BEV-002 -> 65.00, GRO-003 -> 360.00");
        System.out.println("Commands: price <SKU> <amount> | totals | quit");

        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        String line = null;
        boolean quit = false;
        try {
            while (!quit && (line = in.readLine()) != null) {
                String[] p = line.trim().split("\\s+");
                if (p[0].equalsIgnoreCase("quit")) {
                    quit = true;
                } else if (p[0].equalsIgnoreCase("totals")) {
                    impl.receivedTotals().forEach((k, v) -> System.out.println(k + " -> " + v));
                } else if (p[0].equalsIgnoreCase("price") && p.length == 3) {
                    try {
                        impl.publishPriceUpdate(p[1], new BigDecimal(p[2]));
                        System.out.println("Queued " + p[1] + " -> " + p[2]);
                    } catch (NumberFormatException e) {
                        System.out.println("Not a number: " + p[2]);
                    }
                } else if (!line.isBlank()) {
                    System.out.println("Unknown command");
                }
            }
        } catch (IOException e) {
            System.out.println("Console closed: " + e.getMessage());
        }
        if (!quit) {
            Thread.currentThread().join(); // stdin closed (e.g. run in background): keep serving
        }
        stop(registry, impl);
        System.out.println("Stopped.");
    }
}
