package ke.pos.service;

import ke.pos.dao.UserDao;
import ke.pos.model.Permission;
import ke.pos.model.Role;
import ke.pos.model.User;
import org.mindrot.jbcrypt.BCrypt;

import java.util.List;
import java.util.regex.Pattern;

/** Account management. Only users with {@link Permission#MANAGE_USERS} (ADMIN) may use it. */
public class UserAdminService {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,50}");
    /** Minimum accepted password length. */
    public static final int MIN_PASSWORD_LENGTH = 8;

    private final UserDao users;

    /** @param users DAO used to read and write accounts */
    public UserAdminService(UserDao users) {
        this.users = users;
    }

    /**
     * Creates an account. The password is hashed with BCrypt before it reaches the database.
     *
     * @param actor    the signed-in user (needs {@link Permission#MANAGE_USERS})
     * @param username login name: 3-50 letters, digits, dot, dash or underscore
     * @param fullName display name
     * @param password plain-text password, at least {@value #MIN_PASSWORD_LENGTH} characters
     * @param role     the new account's role
     * @return the id of the new user
     * @throws PermissionDeniedException if the actor is not allowed
     * @throws IllegalArgumentException  if an input is invalid or the username already exists
     * @throws ke.pos.dao.DaoException   on database failure
     */
    public long create(User actor, String username, String fullName, String password, Role role) {
        Permissions.require(actor, Permission.MANAGE_USERS);
        String name = username == null ? "" : username.trim();
        if (!USERNAME.matcher(name).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3-50 characters: letters, digits, '.', '-' or '_'.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (role == null) {
            throw new IllegalArgumentException("Choose a role.");
        }
        if (users.findByUsername(name).isPresent()) {
            throw new IllegalArgumentException("The username '" + name + "' is already taken.");
        }
        return users.create(name.toLowerCase(), BCrypt.hashpw(password, BCrypt.gensalt(10)), fullName.trim(), role);
    }

    /**
     * Lists all accounts.
     *
     * @param actor the signed-in user (needs {@link Permission#MANAGE_USERS})
     * @return all users ordered by username
     * @throws PermissionDeniedException if the actor is not allowed
     */
    public List<User> list(User actor) {
        Permissions.require(actor, Permission.MANAGE_USERS);
        return users.findAll();
    }
}
