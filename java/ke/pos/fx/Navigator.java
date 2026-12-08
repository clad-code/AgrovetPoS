package ke.pos.fx;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ke.pos.AppContext;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Switches the primary stage between the login and POS screens and hands controllers the AppContext. */
public final class Navigator {
    private static Stage stage;
    private static AppContext context;

    private Navigator() {
    }

    static void init(Stage primary, AppContext ctx) {
        stage = primary;
        context = ctx;
    }

    public static AppContext context() {
        return context;
    }

    public static void showLogin() {
        show("/fxml/login.fxml", "Kenya POS - Sign in", 420, 330);
    }

    public static void showPos() {
        show("/fxml/pos.fxml", "Kenya POS", 1150, 700);
    }

    private static void show(String fxml, String title, double width, double height) {
        try {
            Parent root = FXMLLoader.load(Navigator.class.getResource(fxml));
            stage.setTitle(title);
            stage.setScene(new Scene(root, width, height));
            stage.centerOnScreen();
            stage.show();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load " + fxml, e);
        }
    }
}
