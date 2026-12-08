package ke.pos.service;

/** Thrown when a user attempts something their role does not allow. */
public class PermissionDeniedException extends RuntimeException {
    /** @param message explanation naming the user and the missing permission */
    public PermissionDeniedException(String message) {
        super(message);
    }
}
