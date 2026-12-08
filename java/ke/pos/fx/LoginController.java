package ke.pos.fx;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import ke.pos.AppContext;
import ke.pos.dao.DaoException;
import ke.pos.model.User;
import ke.pos.service.AuthService;

/** Login screen. Authentication runs in a Task; after 3 failures the button is disabled for 30 seconds. */
public class LoginController {
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Button loginButton;
    @FXML private Label messageLabel;
    @FXML private ProgressIndicator progress;

    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    private final BooleanProperty locked = new SimpleBooleanProperty(false);
    private AppContext ctx;
    private Timeline countdown;

    @FXML
    private void initialize() {
        ctx = Navigator.context();
        progress.visibleProperty().bind(busy);
        loginButton.disableProperty().bind(busy.or(locked)
                .or(usernameField.textProperty().isEmpty())
                .or(passwordField.textProperty().isEmpty()));
    }

    @FXML
    private void onLogin() {
        if (loginButton.isDisabled()) {
            return; // Enter in the password field must not bypass the lock-out
        }
        String username = usernameField.getText();
        String password = passwordField.getText();
        Task<User> task = new Task<>() {
            @Override
            protected User call() {
                return ctx.auth().login(username, password);
            }
        };
        busy.set(true);
        messageLabel.setText("");
        task.setOnSucceeded(e -> {
            busy.set(false);
            ctx.setCurrentUser(task.getValue());
            Navigator.showPos();
        });
        task.setOnFailed(e -> {
            busy.set(false);
            passwordField.clear();
            Throwable ex = task.getException();
            if (ex instanceof AuthService.LockedException lockedEx) {
                startLock(lockedEx.getSeconds());
            } else if (ex instanceof AuthService.BadCredentialsException bad) {
                messageLabel.setText("Invalid username or password. Attempts left: " + bad.getAttemptsLeft());
            } else {
                String header = ex instanceof DaoException ? "Database error" : "Sign-in failed";
                Alert alert = new Alert(Alert.AlertType.ERROR, String.valueOf(ex.getMessage()), ButtonType.OK);
                alert.setHeaderText(header);
                alert.showAndWait();
            }
        });
        ctx.executor().execute(task);
    }

    private void startLock(long seconds) {
        locked.set(true);
        int[] left = {(int) seconds};
        messageLabel.setText(lockText(left[0]));
        if (countdown != null) {
            countdown.stop();
        }
        countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            left[0]--;
            messageLabel.setText(lockText(left[0]));
        }));
        countdown.setCycleCount((int) seconds);
        countdown.setOnFinished(e -> {
            locked.set(false);
            messageLabel.setText("You can try again.");
        });
        countdown.play();
    }

    private static String lockText(int seconds) {
        return "Too many failed attempts. Sign-in is disabled for " + Math.max(seconds, 0) + " s.";
    }
}
