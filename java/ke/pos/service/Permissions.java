package ke.pos.service;

import ke.pos.model.Permission;
import ke.pos.model.User;

/** Central permission check used by every service and UI action. */
public final class Permissions {
    private Permissions() {
    }

    /**
     * Ensures the user's role grants a permission.
     *
     * @param user       the acting user (must not be null)
     * @param permission the permission required
     * @throws PermissionDeniedException if the role does not grant it
     */
    public static void require(User user, Permission permission) {
        if (user == null || !user.role().has(permission)) {
            String who = user == null ? "Nobody is signed in" : user.username() + " (" + user.role() + ")";
            throw new PermissionDeniedException(who + " is not allowed to perform " + permission + ".");
        }
    }
}
