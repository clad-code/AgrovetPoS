package ke.pos.swing;

import ke.pos.AppContext;
import ke.pos.model.User;
import ke.pos.service.AuthService;

import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.GridLayout;

/** Stand-alone entry point for the Swing back office (asks for a login first). */
public final class BackOfficeMain {
    private BackOfficeMain() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            AppContext ctx;
            try {
                ctx = AppContext.create();
            } catch (RuntimeException e) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "Database error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            while (true) {
                JTextField user = new JTextField();
                JPasswordField pass = new JPasswordField();
                JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
                form.add(new javax.swing.JLabel("Username"));
                form.add(user);
                form.add(new javax.swing.JLabel("Password"));
                form.add(pass);
                if (JOptionPane.showConfirmDialog(null, form, "Back office sign-in",
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                    return;
                }
                try {
                    User u = ctx.auth().login(user.getText(), new String(pass.getPassword()));
                    ctx.setCurrentUser(u);
                    BackOfficeFrame.open(ctx, u);
                    return;
                } catch (AuthService.LockedException | AuthService.BadCredentialsException e) {
                    JOptionPane.showMessageDialog(null, e.getMessage(), "Sign-in failed", JOptionPane.WARNING_MESSAGE);
                }
            }
        });
    }
}
