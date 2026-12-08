package ke.pos.dao;

import ke.pos.db.DbConfig;
import ke.pos.model.DailySummary;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Product;
import ke.pos.model.Receipt;
import ke.pos.model.ReceiptLine;
import ke.pos.model.SaleLine;
import ke.pos.payment.PaymentService;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** Data access for sales. {@link #recordSale} is a single atomic transaction. */
public class SalesDao {
    private final DbConfig db;

    /** @param db connection settings used for every call */
    public SalesDao(DbConfig db) {
        this.db = db;
    }

    /**
     * Records a sale atomically. Inside one transaction it locks each product row, checks stock, decrements
     * stock, prices the lines from the database (not from the client), validates payment, and writes the sale
     * and its lines. Any failure rolls everything back, leaving stock untouched.
     *
     * @param cashierId id of the user making the sale
     * @param lines     requested products and quantities (duplicates are merged)
     * @param method    CASH or MPESA
     * @param tendered  cash handed over (required for CASH, ignored for MPESA)
     * @param mpesaRef  M-Pesa reference (required for MPESA)
     * @return the immutable receipt
     * @throws InsufficientStockException if any product lacks stock (transaction rolled back)
     * @throws ke.pos.payment.InvalidPaymentException if payment details are invalid (transaction rolled back)
     * @throws DaoException on database failure (transaction rolled back)
     */
    public Receipt recordSale(long cashierId, List<SaleLine> lines, PaymentMethod method,
                              BigDecimal tendered, String mpesaRef) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("The cart is empty.");
        }
        Map<Long, Integer> wanted = new TreeMap<>(); // sorted ids -> consistent lock order
        for (SaleLine l : lines) {
            wanted.merge(l.productId(), l.quantity(), Integer::sum);
        }

        Connection c = null;
        try {
            c = db.getConnection();
            c.setAutoCommit(false);

            List<ReceiptLine> receiptLines = new ArrayList<>();
            List<long[]> productIds = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (Map.Entry<Long, Integer> e : wanted.entrySet()) {
                Product p = lockProduct(c, e.getKey());
                int qty = e.getValue();
                if (p.stock() < qty) {
                    throw new InsufficientStockException(p.name(), qty, p.stock());
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE products SET stock = stock - ? WHERE id = ? AND stock >= ?")) {
                    ps.setInt(1, qty);
                    ps.setLong(2, p.id());
                    ps.setInt(3, qty);
                    if (ps.executeUpdate() != 1) {
                        throw new InsufficientStockException(p.name(), qty, p.stock());
                    }
                }
                BigDecimal lineTotal = p.price().multiply(BigDecimal.valueOf(qty));
                receiptLines.add(new ReceiptLine(p.name(), p.price(), qty, lineTotal));
                productIds.add(new long[]{p.id()});
                total = total.add(lineTotal);
            }

            BigDecimal paid;
            BigDecimal change;
            String ref = null;
            if (method == PaymentMethod.CASH) {
                change = PaymentService.cashChange(total, tendered);
                paid = tendered;
            } else {
                ref = PaymentService.normaliseMpesaReference(mpesaRef);
                paid = total;
                change = BigDecimal.ZERO.setScale(2);
            }

            LocalDateTime now = LocalDateTime.now().withNano(0);
            String cashierName = cashierName(c, cashierId);
            long saleId;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO sales (sale_time, cashier_id, payment_method, mpesa_ref, total, tendered, change_given) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setTimestamp(1, Timestamp.valueOf(now));
                ps.setLong(2, cashierId);
                ps.setString(3, method.name());
                ps.setString(4, ref);
                ps.setBigDecimal(5, total);
                ps.setBigDecimal(6, paid);
                ps.setBigDecimal(7, change);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    saleId = keys.getLong(1);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO sale_items (sale_id, product_id, product_name, unit_price, quantity, line_total) "
                            + "VALUES (?, ?, ?, ?, ?, ?)")) {
                int i = 0;
                for (ReceiptLine rl : receiptLines) {
                    ps.setLong(1, saleId);
                    ps.setLong(2, productIds.get(i++)[0]);
                    ps.setString(3, rl.productName());
                    ps.setBigDecimal(4, rl.unitPrice());
                    ps.setInt(5, rl.quantity());
                    ps.setBigDecimal(6, rl.lineTotal());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
            return new Receipt(saleId, now, cashierName, method, ref, receiptLines, total, paid, change);
        } catch (SQLException e) {
            rollbackQuietly(c);
            throw new DaoException("Could not record the sale (rolled back): " + e.getMessage(), e);
        } catch (RuntimeException e) {
            rollbackQuietly(c); // includes InsufficientStockException and InvalidPaymentException
            throw e;
        } finally {
            closeQuietly(c);
        }
    }

    /**
     * Lists the ids of sales made on a day, oldest first.
     *
     * @param day the trading day
     * @return sale ids
     * @throws DaoException on database failure
     */
    public List<Long> findSaleIds(LocalDate day) {
        String sql = "SELECT id FROM sales WHERE sale_time >= ? AND sale_time < ? ORDER BY sale_time, id";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(day.atStartOfDay()));
            ps.setTimestamp(2, Timestamp.valueOf(day.plusDays(1).atStartOfDay()));
            try (ResultSet rs = ps.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
                return ids;
            }
        } catch (SQLException e) {
            throw new DaoException("Could not list sales: " + e.getMessage(), e);
        }
    }

    /**
     * Loads one sale as a receipt.
     *
     * @param saleId sale id
     * @return the receipt, or empty if the id is unknown
     * @throws DaoException on database failure
     */
    public Optional<Receipt> findReceipt(long saleId) {
        String head = "SELECT s.sale_time, s.payment_method, s.mpesa_ref, s.total, s.tendered, s.change_given, "
                + "u.full_name FROM sales s JOIN users u ON u.id = s.cashier_id WHERE s.id = ?";
        String items = "SELECT product_name, unit_price, quantity, line_total FROM sale_items WHERE sale_id = ? ORDER BY id";
        try (Connection c = db.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(head)) {
                ps.setLong(1, saleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    LocalDateTime time = rs.getTimestamp("sale_time").toLocalDateTime();
                    PaymentMethod method = PaymentMethod.valueOf(rs.getString("payment_method"));
                    String ref = rs.getString("mpesa_ref");
                    BigDecimal total = rs.getBigDecimal("total");
                    BigDecimal paid = rs.getBigDecimal("tendered");
                    BigDecimal change = rs.getBigDecimal("change_given");
                    String cashier = rs.getString("full_name");
                    List<ReceiptLine> lines = new ArrayList<>();
                    try (PreparedStatement ips = c.prepareStatement(items)) {
                        ips.setLong(1, saleId);
                        try (ResultSet irs = ips.executeQuery()) {
                            while (irs.next()) {
                                lines.add(new ReceiptLine(irs.getString("product_name"), irs.getBigDecimal("unit_price"),
                                        irs.getInt("quantity"), irs.getBigDecimal("line_total")));
                            }
                        }
                    }
                    return Optional.of(new Receipt(saleId, time, cashier, method, ref, lines, total, paid, change));
                }
            }
        } catch (SQLException e) {
            throw new DaoException("Could not load sale " + saleId + ": " + e.getMessage(), e);
        }
    }

    /**
     * Totals the sales of one day, split by payment method.
     *
     * @param day the trading day
     * @return the summary (zeros if there were no sales)
     * @throws DaoException on database failure
     */
    public DailySummary summarize(LocalDate day) {
        String sql = "SELECT payment_method, COUNT(*), COALESCE(SUM(total), 0) FROM sales "
                + "WHERE sale_time >= ? AND sale_time < ? GROUP BY payment_method";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(day.atStartOfDay()));
            ps.setTimestamp(2, Timestamp.valueOf(day.plusDays(1).atStartOfDay()));
            int count = 0;
            BigDecimal cash = BigDecimal.ZERO.setScale(2);
            BigDecimal mpesa = BigDecimal.ZERO.setScale(2);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    count += rs.getInt(2);
                    BigDecimal sum = rs.getBigDecimal(3).setScale(2);
                    if (PaymentMethod.valueOf(rs.getString(1)) == PaymentMethod.CASH) {
                        cash = sum;
                    } else {
                        mpesa = sum;
                    }
                }
            }
            return new DailySummary(day, count, cash.add(mpesa), cash, mpesa);
        } catch (SQLException e) {
            throw new DaoException("Could not summarise sales: " + e.getMessage(), e);
        }
    }

    /**
     * Counts all recorded sales.
     *
     * @return number of rows in {@code sales}
     * @throws DaoException on database failure
     */
    public int countSales() {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM sales");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DaoException("Could not count sales: " + e.getMessage(), e);
        }
    }

    private static Product lockProduct(Connection c, long id) throws SQLException {
        String sql = "SELECT id, sku, name, category, price, stock FROM products WHERE id = ? AND active = TRUE FOR UPDATE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DaoException("A product in the cart is no longer available (id " + id + ").");
                }
                return new Product(rs.getLong("id"), rs.getString("sku"), rs.getString("name"),
                        rs.getString("category"), rs.getBigDecimal("price"), rs.getInt("stock"));
            }
        }
    }

    private static String cashierName(Connection c, long cashierId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT full_name FROM users WHERE id = ?")) {
            ps.setLong(1, cashierId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DaoException("Unknown cashier (id " + cashierId + ").");
                }
                return rs.getString(1);
            }
        }
    }

    private static void rollbackQuietly(Connection c) {
        if (c != null) {
            try {
                c.rollback();
            } catch (SQLException ignored) {
                // connection is closed next; the database discards the open transaction
            }
        }
    }

    private static void closeQuietly(Connection c) {
        if (c != null) {
            try {
                c.setAutoCommit(true);
                c.close();
            } catch (SQLException ignored) {
                // nothing more to do
            }
        }
    }
}
