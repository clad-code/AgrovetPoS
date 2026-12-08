package ke.pos.payment;

/** Thrown when payment details are missing, malformed or insufficient. */
public class InvalidPaymentException extends RuntimeException {
    public InvalidPaymentException(String message) {
        super(message);
    }
}
