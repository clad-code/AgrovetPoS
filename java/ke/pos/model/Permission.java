package ke.pos.model;

/** Fine-grained actions a {@link Role} may be allowed to perform. */
public enum Permission {
    SELL,
    VIEW_PRODUCTS,
    ACCESS_BACK_OFFICE,
    EDIT_PRODUCTS,
    DELETE_PRODUCTS,
    VIEW_REPORTS,
    SYNC,
    MANAGE_USERS
}
