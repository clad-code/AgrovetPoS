package ke.pos.dao;

import ke.pos.db.DbConfig;
import ke.pos.model.Role;
import ke.pos.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Data access for the {@code users} table. */
public class UserDao {
    private final DbConfig db;

    /** @param db connection settings used for every call */
    public UserDao(DbConfig db) {
        this.db = db;
    }

    /**
     * Finds a user by username (case-insensitive).
     *
     * @param username the login name
     * @return the user, or empty if none matches
     * @throws DaoException on database failure
     */
    public Optional<User> findByUsername(String username) {
        String sql = "SELECT id, username, password_hash, full_name, role FROM users WHERE LOWER(username) = LOWER(?)";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DaoException("Could not look up user: " + e.getMessage(), e);
        }
    }

    /**
     * Lists all users ordered by username.
     *
     * @return the users
     * @throws DaoException on database failure
     */
    public List<User> findAll() {
        String sql = "SELECT id, username, password_hash, full_name, role FROM users ORDER BY username";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<User> out = new ArrayList<>();
            while (rs.next()) {
                out.add(map(rs));
            }
            return out;
        } catch (SQLException e) {
            throw new DaoException("Could not list users: " + e.getMessage(), e);
        }
    }

    /**
     * Inserts a user. The caller must supply a BCrypt hash, never a plain-text password.
     *
     * @return the generated id
     * @throws DaoException on database failure (for example a duplicate username)
     */
    public long create(String username, String passwordHash, String fullName, Role role) {
        String sql = "INSERT INTO users (username, password_hash, full_name, role) VALUES (?, ?, ?, ?)";
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, fullName);
            ps.setString(4, role.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new DaoException("Could not create user '" + username + "': " + e.getMessage(), e);
        }
    }

    /**
     * Counts the users.
     *
     * @return number of rows in {@code users}
     * @throws DaoException on database failure
     */
    public int count() {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DaoException("Could not count users: " + e.getMessage(), e);
        }
    }

    private static User map(ResultSet rs) throws SQLException {
        return new User(rs.getLong("id"), rs.getString("username"), rs.getString("password_hash"),
                rs.getString("full_name"), Role.valueOf(rs.getString("role")));
    }
}
