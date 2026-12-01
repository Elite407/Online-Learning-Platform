package com.olp.security;

import com.olp.entity.User;
import com.olp.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * High-performance, short-TTL cache for user security identity lookups.
 * Eliminates redundant database roundtrips on every authenticated request
 * in JwtAuthenticationFilter while guaranteeing security consistency via
 * explicit invalidation on user mutations (role change, suspension, deletion).
 */
@Service
public class UserSecurityIdentityCache {

    private static final Logger log = LoggerFactory.getLogger(UserSecurityIdentityCache.class);

    private final UserRepository userRepository;
    private final ConcurrentMap<Integer, CachedUserEntry> cache = new ConcurrentHashMap<>();

    private long ttlMillis = 180_000L; // default 3 minutes
    private int maxCapacity = 10_000;

    @Autowired
    public UserSecurityIdentityCache(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserSecurityIdentityCache(UserRepository userRepository, long ttlMillis, int maxCapacity) {
        this.userRepository = userRepository;
        this.ttlMillis = ttlMillis;
        this.maxCapacity = maxCapacity;
    }

    @Value("${app.auth.cache-ttl-seconds:180}")
    public void setTtlSeconds(long ttlSeconds) {
        if (ttlSeconds > 0) {
            this.ttlMillis = ttlSeconds * 1000L;
        }
    }

    @Value("${app.auth.cache-max-capacity:10000}")
    public void setMaxCapacity(int maxCapacity) {
        if (maxCapacity > 0) {
            this.maxCapacity = maxCapacity;
        }
    }

    /**
     * Resolves the user identity by userId, serving from cache if fresh,
     * or querying the database and storing with short TTL.
     */
    public Optional<User> getUserById(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }

        Instant now = Instant.now();
        CachedUserEntry entry = cache.get(userId);

        if (entry != null && !entry.isExpired(now)) {
            return Optional.ofNullable(entry.user());
        }

        // Cache miss or expired: fetch from repository
        Optional<User> userOpt = userRepository.findById(userId);

        if (cache.size() >= maxCapacity) {
            evictExpired(now);
            if (cache.size() >= maxCapacity) {
                // If still saturated, clear to prevent unbounded memory growth
                cache.clear();
            }
        }

        cache.put(userId, new CachedUserEntry(userOpt.orElse(null), now.plusMillis(ttlMillis)));
        return userOpt;
    }

    /**
     * Evicts the cached entry for the given user ID.
     * Must be invoked whenever user role, account status, or credentials change.
     */
    public void invalidate(Integer userId) {
        if (userId != null) {
            cache.remove(userId);
            log.debug("[UserCache] Invalidated cache for userId: {}", userId);
        }
    }

    /**
     * Evicts all entries in the cache.
     */
    public void invalidateAll() {
        cache.clear();
        log.debug("[UserCache] Flushed all user identity entries.");
    }

    /**
     * Updates or warms the cache entry with an already loaded user instance.
     */
    public void put(User user) {
        if (user != null && user.getId() != null) {
            cache.put(user.getId(), new CachedUserEntry(user, Instant.now().plusMillis(ttlMillis)));
        }
    }

    public int size() {
        return cache.size();
    }

    private void evictExpired(Instant now) {
        cache.entrySet().removeIf(e -> e.getValue().isExpired(now));
    }

    private record CachedUserEntry(User user, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return now.isAfter(expiresAt);
        }
    }
}
