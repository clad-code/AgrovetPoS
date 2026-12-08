package ke.pos.admin;

import ke.pos.AppContext;
import ke.pos.model.Role;
import ke.pos.model.User;

import java.io.Console;
import java.util.Arrays;
import java.util.Scanner;

/**
 * Command-line tool to create an account. You sign in as an ADMIN first, then enter the new user's details.
 * Run: {@code mvn compile exec:java -Dexec.mainClass=ke.pos.admin.CreateUserMain}
 */
public final class CreateUserMain {
    private CreateUserMain() {
    }

    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        Console console = System.console();
        AppContext ctx = AppContext.create();
        try {
            System.out.println("Sign in as an ADMIN to continue.");
            User admin = ctx.auth().login(ask(in, "Admin username: "), secret(console, in, "Admin password: "));

            System.out.println("\nNew account");
            String username = ask(in, "Username: ");
            String fullName = ask(in, "Full name: ");
            String password = secret(console, in, "Password (min 8 chars): ");
            if (!password.equals(secret(console, in, "Repeat password: "))) {
                System.out.println("Passwords do not match. Nothing was created.");
                return;
            }
            Role role = Role.valueOf(ask(in, "Role " + Arrays.toString(Role.values()) + ": ")
                    .trim().toUpperCase());

            long id = ctx.userAdmin().create(admin, username, fullName, password, role);
            System.out.println("Created " + username.trim().toLowerCase() + " (" + role + "), id " + id);
        } catch (IllegalArgumentException | ke.pos.service.AuthService.BadCredentialsException
                 | ke.pos.service.AuthService.LockedException | ke.pos.service.PermissionDeniedException
                 | ke.pos.dao.DaoException e) {
            System.out.println("Not created: " + e.getMessage());
        } finally {
            ctx.shutdown();
        }
    }

    private static String ask(Scanner in, String prompt) {
        System.out.print(prompt);
        return in.nextLine();
    }

    private static String secret(Console console, Scanner in, String prompt) {
        if (console != null) {
            char[] chars = console.readPassword(prompt);
            return chars == null ? "" : new String(chars);
        }
        return ask(in, prompt); // no console (IDE / Maven): the password will be visible as you type
    }
}
