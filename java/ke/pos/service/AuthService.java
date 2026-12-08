package ke.pos.service;

import ke.pos.dao.UserDao;
import ke.pos.model.User;
import org.mindrot.jbcrypt.BCrypt;

import java.util.Locale;
import java.util.Optional;

/** Verifies credentials against BCrypt hashes and applies the failed-attempt lock-out. */
public class AuthService {

    /** Thrown when the account is temporarily locked. */
    public static class LockedException extends RuntimeException {
        private final long seconds;

        /** @param seconds seconds until the next attempt is allowed */
        public LockedException(long seconds) {
            super("Too many failed attempts. Try again in " + seconds + " seconds.");
            this.seconds = seconds;
        }

        /** @return seconds until the next attempt is allowed */
        public long getSeconds() {
            return seconds;
        }
    }

    /** Thrown when username or password is wrong. */
    public static class BadCredentialsException extends RuntimeException {
        private final int attemptsLeft;

        /** @param attemptsLeft failures still allowed before the lock-out */
        public BadCredentialsException(int attemptsLeft) {
            super("Invalid username or password.");
            this.attemptsLeft = attemptsLeft;
        }

        /** @return failures still allowed before the lock-out */
        public int getAttemptsLeft() {
            return attemptsLeft;
        }
    }

    private static final String DUMMY_HASH = BCrypt.hashpw("not-a-real-password", BCrypt.gensalt(10));

    private final UserDao users;
    private final LoginThrottle throttle;

    /**
     * @param users    where accounts are looked up
     * @param throttle failed-attempt policy
     */
    public AuthService(UserDao users, LoginThrottle throttle) {
        this.users = users;
        this.throttle = throttle;
    }

    /**
     * Authenticates a user. Passwords are only ever checked with {@link BCrypt#checkpw}, never compared as text.
     *
     * @param username login name
     * @param password plain-text password typed by the user
     * @return the authenticated user
     * @throws LockedException         if the lock-out is active (3 failures, 30 seconds)
     * @throws BadCredentialsException if the credentials are wrong
     */
    public User login(String username, String password) {
        String key = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        long locked = throttle.remainingSeconds(key);
        if (locked > 0) {
            throw new LockedException(locked);
        }
        Optional<User> user = key.isEmpty() ? Optional.empty() : users.findByUsername(key);
        String hash = user.map(User::passwordHash).orElse(DUMMY_HASH); // same work for unknown users
        boolean ok = checkQuietly(password, hash) && user.isPresent();
        if (!ok) {
            throttle.recordFailure(key);
            long nowLocked = throttle.remainingSeconds(key);
            if (nowLocked > 0) {
                throw new LockedException(nowLocked);
            }
            throw new BadCredentialsException(throttle.attemptsLeft(key));
        }
        throttle.recordSuccess(key);
        return user.get();
    }

    /** @return seconds the username is still locked for, or 0 */
    public long lockSecondsRemaining(String username) {
        return throttle.remainingSeconds(username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean checkQuietly(String password, String hash) {
        if (password == null || password.isEmpty()) {
            return false;
        }
        try {
            return BCrypt.checkpw(password, hash);
        } catch (IllegalArgumentException invalidHash) {
            return false;
        }
    }
}
