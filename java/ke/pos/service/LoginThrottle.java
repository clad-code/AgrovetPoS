package ke.pos.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Locks a login key for a fixed time after too many consecutive failures. Thread-safe. */
public final class LoginThrottle {
    private record State(int failures, Instant lockedUntil) {
    }

    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, State> states = new HashMap<>();

    /** Default policy: 3 failures lock the key for 30 seconds. */
    public LoginThrottle() {
        this(3, Duration.ofSeconds(30), Clock.systemUTC());
    }

    /**
     * @param maxFailures consecutive failures that trigger the lock
     * @param lockDuration how long the key stays locked
     * @param clock time source (injectable for tests)
     */
    public LoginThrottle(int maxFailures, Duration lockDuration, Clock clock) {
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
        this.clock = clock;
    }

    /** @return seconds left on the lock (rounded up), or 0 if the key may try to log in */
    public synchronized long remainingSeconds(String key) {
        State s = states.get(key);
        if (s == null || s.lockedUntil() == null) {
            return 0;
        }
        Duration left = Duration.between(clock.instant(), s.lockedUntil());
        if (left.isNegative() || left.isZero()) {
            states.remove(key); // lock expired: start counting from zero again
            return 0;
        }
        return (left.toMillis() + 999) / 1000;
    }

    /** Records a failed attempt; the maxFailures-th failure starts the lock. */
    public synchronized void recordFailure(String key) {
        if (remainingSeconds(key) > 0) {
            return;
        }
        State s = states.getOrDefault(key, new State(0, null));
        int failures = s.failures() + 1;
        if (failures >= maxFailures) {
            states.put(key, new State(0, clock.instant().plus(lockDuration)));
        } else {
            states.put(key, new State(failures, null));
        }
    }

    /** Clears the failure count after a successful login. */
    public synchronized void recordSuccess(String key) {
        states.remove(key);
    }

    /** @return failures still allowed before the lock starts */
    public synchronized int attemptsLeft(String key) {
        State s = states.get(key);
        return maxFailures - (s == null ? 0 : s.failures());
    }
}
