package ke.pos.fx;

/** Plain main class for IDEs / fat JARs where the main class must not extend Application. */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        MainApp.main(args);
    }
}
