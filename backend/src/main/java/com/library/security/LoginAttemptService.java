package com.library.security;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory sliding-window limiter for failed login attempts.
 * Keyed by username + client IP; successful logins clear the counter.
 */
@Component
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(10);

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public void checkAllowed(String username, String clientIp) {
        Deque<Instant> attempts = failures.get(key(username, clientIp));
        if (attempts == null) {
            return;
        }
        synchronized (attempts) {
            prune(attempts);
            if (attempts.size() >= MAX_FAILURES) {
                throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS,
                        "Too many login attempts; try again later");
            }
        }
    }

    public void onFailure(String username, String clientIp) {
        String key = key(username, clientIp);
        Deque<Instant> attempts = failures.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (attempts) {
            prune(attempts);
            attempts.addLast(Instant.now());
        }
    }

    public void onSuccess(String username, String clientIp) {
        failures.remove(key(username, clientIp));
    }

    private void prune(Deque<Instant> attempts) {
        Instant cutoff = Instant.now().minus(WINDOW);
        while (!attempts.isEmpty() && attempts.peekFirst().isBefore(cutoff)) {
            attempts.removeFirst();
        }
    }

    private String key(String username, String clientIp) {
        return username.toLowerCase(Locale.ROOT) + "|" + clientIp;
    }
}
