package ke.pos.dao;

/** Unchecked wrapper for database failures; the message is safe to show in an Alert dialog. */
public class DaoException extends RuntimeException {
    /** @param message user-presentable description of the failure */
    public DaoException(String message) {
        super(message);
    }

    /**
     * @param message user-presentable description of the failure
     * @param cause   the underlying exception
     */
    public DaoException(String message, Throwable cause) {
        super(message, cause);
    }
}
