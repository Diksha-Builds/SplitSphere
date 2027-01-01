package com.splitsphere.service.auth;

import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.util.PasswordUtil;
import com.splitsphere.util.SessionRegistry;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DeleteAccountRulesTest {

    @Test
    void formatDeletedDisplayNameAppendsOnceAndRespectsColumnLimit() {
        assertEquals("Rohan Kulkarni (deleted account)",
                AuthService.formatDeletedDisplayName("Rohan Kulkarni"));
        assertEquals("Rohan Kulkarni (deleted account)",
                AuthService.formatDeletedDisplayName("Rohan Kulkarni (deleted account)"));
        String longName = "A".repeat(120);
        String formatted = AuthService.formatDeletedDisplayName(longName);
        assertTrue(formatted.length() <= 100);
        assertTrue(formatted.endsWith(" (deleted account)"));
        assertEquals("User (deleted account)", AuthService.formatDeletedDisplayName("   "));
    }

    @Test
    void generateDeletedEmailPlaceholderIsUniqueAndValidLength() {
        String e1 = AuthService.generateDeletedEmailPlaceholder(42);
        String e2 = AuthService.generateDeletedEmailPlaceholder(42);
        assertNotEquals(e1, e2);
        assertTrue(e1.endsWith("@deleted.invalid"));
        assertTrue(e1.length() <= 150);
    }

    @Test
    void unusablePasswordHashNeverMatchesPasswordVerify() {
        String hash = AuthService.generateUnusablePasswordHash();
        assertFalse(PasswordUtil.verify("Pass1234", hash));
        assertFalse(PasswordUtil.verify(hash, hash));
        assertFalse(PasswordUtil.verify("", hash));
    }

    @Test
    void buildDeletionBlockerMessageDescribesAllReasonsAndHouseholds() {
        HouseholdMemberDao.DeletionHouseholdSummary h1 =
                new HouseholdMemberDao.DeletionHouseholdSummary(
                        1, "Flat 302", new BigDecimal("500.00"), new BigDecimal("200.00"), 1, 2, 0);
        HouseholdMemberDao.DeletionHouseholdSummary h2 =
                new HouseholdMemberDao.DeletionHouseholdSummary(
                        2, "Green Nest", new BigDecimal("0.00"), new BigDecimal("0.00"), 0, 1, 0);

        String msg = AuthService.buildDeletionBlockerMessage(List.of(h1, h2));
        assertTrue(msg.contains("Flat 302"));
        assertTrue(msg.contains("you owe ₹500.00"));
        assertTrue(msg.contains("you are owed ₹200.00"));
        assertTrue(msg.contains("1 payment(s) awaiting proof"));
        assertTrue(msg.contains("2 payment(s) awaiting approval"));
        assertTrue(msg.contains("Green Nest"));
        assertTrue(msg.contains("1 payment(s) awaiting approval"));
    }

    @Test
    void sessionRegistryInvalidatesAllSessionsForTargetUserOnly() {
        AtomicInteger user1Calls = new AtomicInteger();
        AtomicInteger user2Calls = new AtomicInteger();

        HttpSession s1 = fakeSession(user1Calls);
        HttpSession s2 = fakeSession(user1Calls);
        HttpSession sOther = fakeSession(user2Calls);

        SessionRegistry.register(991, s1);
        SessionRegistry.register(991, s2);
        SessionRegistry.register(992, sOther);

        int count = SessionRegistry.invalidateAllForUser(991);
        assertEquals(2, count);
        assertEquals(2, user1Calls.get());
        assertEquals(0, user2Calls.get());

        // Cleanup second test user
        assertEquals(1, SessionRegistry.invalidateAllForUser(992));
        assertEquals(1, user2Calls.get());
    }

    private static HttpSession fakeSession(AtomicInteger invalidateCounter) {
        return (HttpSession) Proxy.newProxyInstance(
                HttpSession.class.getClassLoader(),
                new Class<?>[]{HttpSession.class},
                (proxy, method, args) -> {
                    if ("invalidate".equals(method.getName())) {
                        invalidateCounter.incrementAndGet();
                        return null;
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    if ("toString".equals(method.getName())) {
                        return "FakeSession";
                    }
                    return null;
                }
        );
    }
}
