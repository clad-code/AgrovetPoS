package ke.pos.service;

import ke.pos.dao.SalesDao;
import ke.pos.model.Permission;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Receipt;
import ke.pos.model.SaleLine;
import ke.pos.model.User;
import ke.pos.payment.PaymentService;

import java.math.BigDecimal;
import java.util.List;

/** Orchestrates a checkout: permission check, payment validation, then the atomic database sale. */
public class CheckoutService {
    private final SalesDao sales;

    /** @param sales DAO that performs the atomic sale transaction */
    public CheckoutService(SalesDao sales) {
        this.sales = sales;
    }

    /**
     * Completes a sale.
     *
     * @param cashier  the signed-in user (needs {@link Permission#SELL})
     * @param lines    products and quantities
     * @param method   payment method
     * @param tendered cash tendered (CASH only)
     * @param mpesaRef M-Pesa reference (MPESA only)
     * @return the immutable receipt
     * @throws PermissionDeniedException if the user may not sell
     * @throws ke.pos.payment.InvalidPaymentException if the payment details are invalid
     * @throws ke.pos.dao.InsufficientStockException if stock ran out (nothing is saved)
     * @throws ke.pos.dao.DaoException on database failure (nothing is saved)
     */
    public Receipt checkout(User cashier, List<SaleLine> lines, PaymentMethod method,
                            BigDecimal tendered, String mpesaRef) {
        Permissions.require(cashier, Permission.SELL);
        if (method == PaymentMethod.MPESA) {
            PaymentService.normaliseMpesaReference(mpesaRef); // fail fast before touching the database
        }
        return sales.recordSale(cashier.id(), lines, method, tendered, mpesaRef);
    }
}
