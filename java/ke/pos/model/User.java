package ke.pos.model;

/** An application account. The password hash is a BCrypt hash, never a plain-text password. */
public record User(long id, String username, String passwordHash, String fullName, Role role) {
    @Override
    public String toString() {
        return "User[" + username + ", " + role + "]";
    }
}
