package ke.pos.fx;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import ke.pos.AppContext;

/** JavaFX entry point: opens the database, then shows the login screen. */
public class MainApp extends Application {
    private AppContext ctx;

    @Override
    public void start(Stage stage) {
        try {
            ctx = AppContext.create();
        } catch (RuntimeException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage(), ButtonType.OK);
            alert.setHeaderText("Database error - the application cannot start");
            alert.showAndWait();
            Platform.exit();
            return;
        }
        Navigator.init(stage, ctx);
        Navigator.showLogin();
    }

    @Override
    public void stop() {
        if (ctx != null) {
            ctx.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
