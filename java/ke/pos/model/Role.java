package ke.pos.model;

import java.util.EnumSet;
import java.util.Set;

/** The three account roles and the permissions each one carries. */
public enum Role {
    CASHIER(EnumSet.of(Permission.SELL, Permission.VIEW_PRODUCTS)),
    SUPERVISOR(EnumSet.of(Permission.SELL, Permission.VIEW_PRODUCTS, Permission.ACCESS_BACK_OFFICE,
            Permission.EDIT_PRODUCTS, Permission.VIEW_REPORTS, Permission.SYNC)),
    ADMIN(EnumSet.allOf(Permission.class));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Set.copyOf(permissions);
    }

    /** @return true if this role grants the given permission */
    public boolean has(Permission permission) {
        return permissions.contains(permission);
    }

    /** @return an immutable view of all permissions of this role */
    public Set<Permission> permissions() {
        return permissions;
    }
}
