package com.portfolio.servicedesk.security;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    public long retryAfterSecondsIfBlocked(String clientIp, String email) {
        String key = key(clientIp, email);
        Deque<Instant> timestamps = failures.get(key);
        if (timestamps == null) {
            return 0;
        }
        Instant now = clock.instant();
        synchronized (timestamps) {
            prune(timestamps, now);
            if (timestamps.size() < MAX_ATTEMPTS) {
                return 0;
            }
            Instant oldest = timestamps.peekFirst();
            long remaining = Duration.between(now, oldest.plus(WINDOW)).getSeconds();
            return Math.max(1L, remaining);
        }
    }

    public void recordFailure(String clientIp, String email) {
        if (failures.size() >= MAX_TRACKED_KEYS) {
            failures.clear();
        }
        String key = key(clientIp, email);
        Instant now = clock.instant();
        Deque<Instant> timestamps = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            prune(timestamps, now);
            timestamps.addLast(now);
        }
    }

    public void recordSuccess(String clientIp, String email) {
        failures.remove(key(clientIp, email));
    }

    private void prune(Deque<Instant> timestamps, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.removeFirst();
        }
    }

    private String key(String clientIp, String email) {
        String ip = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        String em = (email == null) ? "" : email.trim().toLowerCase(Locale.ROOT);
        return ip + "|" + em;
    }
}
