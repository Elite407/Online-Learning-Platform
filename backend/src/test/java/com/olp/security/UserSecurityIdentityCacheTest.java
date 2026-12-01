package com.olp.security;

import com.olp.entity.User;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserSecurityIdentityCacheTest {

    @Mock
    private UserRepository userRepository;

    private UserSecurityIdentityCache cache;

    @BeforeEach
    void setUp() {
        cache = new UserSecurityIdentityCache(userRepository, 5000L, 100);
    }

    @Test
    void testGetUserById_CachesResultAndAvoidsSubsequentRepositoryQueries() {
        User user = new User("Alice", "alice@example.com", "hash", "student", "active");
        user.setId(42);

        when(userRepository.findById(42)).thenReturn(Optional.of(user));

        Optional<User> first = cache.getUserById(42);
        Optional<User> second = cache.getUserById(42);
        Optional<User> third = cache.getUserById(42);

        assertTrue(first.isPresent());
        assertEquals("alice@example.com", first.get().getEmail());
        assertEquals(first.get(), second.get());
        assertEquals(first.get(), third.get());

        // Crucial: Only one database query executed across multiple calls
        verify(userRepository, times(1)).findById(42);
    }

    @Test
    void testGetUserById_NullReturnsEmptyWithoutQuery() {
        Optional<User> res = cache.getUserById(null);
        assertTrue(res.isEmpty());
        verifyNoInteractions(userRepository);
    }

    @Test
    void testInvalidate_ForcesFreshDatabaseQuery() {
        User user = new User("Bob", "bob@example.com", "hash", "student", "active");
        user.setId(99);

        when(userRepository.findById(99)).thenReturn(Optional.of(user));

        cache.getUserById(99);
        verify(userRepository, times(1)).findById(99);

        // Invalidate user entry
        cache.invalidate(99);

        cache.getUserById(99);
        verify(userRepository, times(2)).findById(99);
    }

    @Test
    void testInvalidateAll_FlushesAllEntries() {
        User u1 = new User("User1", "u1@example.com", "hash", "student", "active");
        u1.setId(1);
        User u2 = new User("User2", "u2@example.com", "hash", "instructor", "active");
        u2.setId(2);

        when(userRepository.findById(1)).thenReturn(Optional.of(u1));
        when(userRepository.findById(2)).thenReturn(Optional.of(u2));

        cache.getUserById(1);
        cache.getUserById(2);
        assertEquals(2, cache.size());

        cache.invalidateAll();
        assertEquals(0, cache.size());

        cache.getUserById(1);
        verify(userRepository, times(2)).findById(1);
    }

    @Test
    void testPut_WarmsCacheDirectly() {
        User user = new User("Charlie", "charlie@example.com", "hash", "student", "active");
        user.setId(7);

        cache.put(user);
        Optional<User> found = cache.getUserById(7);

        assertTrue(found.isPresent());
        assertEquals("charlie@example.com", found.get().getEmail());
        verifyNoInteractions(userRepository);
    }

    @Test
    void testCacheExpiration_RequeriesDatabaseAfterTtl() throws InterruptedException {
        // Cache with very short TTL (50ms)
        UserSecurityIdentityCache shortCache = new UserSecurityIdentityCache(userRepository, 50L, 10);
        User user = new User("Dan", "dan@example.com", "hash", "student", "active");
        user.setId(15);

        when(userRepository.findById(15)).thenReturn(Optional.of(user));

        shortCache.getUserById(15);
        verify(userRepository, times(1)).findById(15);

        Thread.sleep(60L);

        shortCache.getUserById(15);
        verify(userRepository, times(2)).findById(15);
    }
}
