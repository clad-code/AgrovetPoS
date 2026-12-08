package ke.pos.dao;

import ke.pos.db.DbConfig;
import ke.pos.model.Product;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Data access for the {@code products} table. Only active products are returned by queries. */
public class ProductDao {
    private static final String COLUMNS = "id, sku, name, category, price, stock";
    private final DbConfig db;

    /** @param db connection settings used for every call */
    public ProductDao(DbConfig db) {
        this.db = db;
    }

    /**
     * Lists all active products ordered by category then name.
     *
     * @return the products
     * @throws DaoException on database failure
     */
    public List<Product> findAll() {
        return query("SELECT " + COLUMNS + " FROM products WHERE active = TRUE ORDER BY category, name");
    }

    /**
     * Searches active products by name, SKU or category (case-insensitive substring match).
     *
     * @param term search text; blank returns every product
     * @return matching products
     * @throws DaoException on database failure
     */
    public List<Product> search(String term) {
        if (term == null || term.isBlank()) {
            return findAll();
        }
        String pattern = "%" + term.trim().toLowerCase(Locale.ROOT) + "%";
        return query("SELECT " + COLUMNS + " FROM products WHERE active = TRUE AND "
                + "(LOWER(name) LIKE ? OR LOWER(sku) LIKE ? OR LOWER(category) LIKE ?) ORDER BY category, name",
                pattern, pattern, pattern);
    }

    /**
     * Finds one active product by id.
     *
     * @param id product id
     * @return the product, or empty
     * @throws DaoException on database failure
     */
    public Optional<Product> findById(long id) {
        List<Product> list = query("SELECT " + COLUMNS + " FROM products WHERE id = ? AND active = TRUE", id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /**
     * Finds active products by id.
     *
     * @param ids product ids; an empty collection returns an empty list
     * @return the matching products
     * @throws DaoException on database failure
     */
    public List<Product> findByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String marks = String.join(",", ids.stream().map(i -> "?").toList());
        return query("SELECT " + COLUMNS + " FROM products WHERE active = TRUE AND id IN (" + marks + ")",
                ids.toArray());
    }

    /**
     * Inserts a new product (the {@code id} of the argument is ignored).
     *
     * @param p the product to save
     * @return the saved product including its generated id
     * @throws DaoException on database failure, including a duplicate SKU
     */
    public Product insert(Product p) {
        String sql = "INSERT INTO products (sku, name, category, price, stock) VALUES (?, ?, ?, ?, ?)";
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, p.sku());
            ps.setString(2, p.name());
            ps.setString(3, p.category());
            ps.setBigDecimal(4, p.price());
            ps.setInt(5, p.stock());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new Product(keys.getLong(1), p.sku(), p.name(), p.category(), p.price(), p.stock());
            }
        } catch (SQLException e) {
            throw translate("add", p.sku(), e);
        }
    }

    /**
     * Updates SKU, name, category, price and stock of an existing product.
     *
     * @param p product with a valid id
     * @throws DaoException if the product does not exist or the update fails
     */
    public void update(Product p) {
        String sql = "UPDATE products SET sku = ?, name = ?, category = ?, price = ?, stock = ? WHERE id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, p.sku());
            ps.setString(2, p.name());
            ps.setString(3, p.category());
            ps.setBigDecimal(4, p.price());
            ps.setInt(5, p.stock());
            ps.setLong(6, p.id());
            if (ps.executeUpdate() != 1) {
                throw new DaoException("Product not found (id " + p.id() + ")");
            }
        } catch (SQLException e) {
            throw translate("update", p.sku(), e);
        }
    }

    /**
     * Deletes a product. A product that already appears on past sales is deactivated instead, so history
     * stays intact.
     *
     * @param id product id
     * @return true if the row was permanently deleted, false if it was only deactivated
     * @throws DaoException on database failure
     */
    public boolean delete(long id) {
        try (Connection c = db.getConnection()) {
            int sold;
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM sale_items WHERE product_id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    sold = rs.getInt(1);
                }
            }
            String sql = sold > 0 ? "UPDATE products SET active = FALSE WHERE id = ?" : "DELETE FROM products WHERE id = ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return sold == 0;
        } catch (SQLException e) {
            throw new DaoException("Could not delete product: " + e.getMessage(), e);
        }
    }

    /**
     * Sets a new price for the product with the given SKU.
     *
     * @param sku   product SKU
     * @param price new unit price (not negative)
     * @return number of rows updated (0 if the SKU is unknown)
     * @throws DaoException on database failure
     */
    public int updatePriceBySku(String sku, BigDecimal price) {
        if (price == null || price.signum() < 0) {
            throw new DaoException("Invalid price for SKU " + sku);
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE products SET price = ? WHERE sku = ? AND active = TRUE")) {
            ps.setBigDecimal(1, price);
            ps.setString(2, sku);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DaoException("Could not update price for " + sku + ": " + e.getMessage(), e);
        }
    }

    /**
     * Counts all products (active or not).
     *
     * @return row count
     * @throws DaoException on database failure
     */
    public int count() {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM products");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DaoException("Could not count products: " + e.getMessage(), e);
        }
    }

    private List<Product> query(String sql, Object... params) {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Product> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new Product(rs.getLong("id"), rs.getString("sku"), rs.getString("name"),
                            rs.getString("category"), rs.getBigDecimal("price"), rs.getInt("stock")));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new DaoException("Could not load products: " + e.getMessage(), e);
        }
    }

    private static DaoException translate(String action, String sku, SQLException e) {
        String state = e.getSQLState();
        if (state != null && state.startsWith("23")) {
            return new DaoException("Cannot " + action + " product: SKU '" + sku
                    + "' already exists or a value breaks a database rule.", e);
        }
        return new DaoException("Could not " + action + " product: " + e.getMessage(), e);
    }
}
