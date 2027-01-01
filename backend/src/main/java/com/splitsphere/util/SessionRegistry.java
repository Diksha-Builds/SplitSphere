package com.splitsphere.util;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active HttpSessions per authenticated userId so deleting an account
 * immediately invalidates ALL active sessions across all devices/tabs.
 */
public class SessionRegistry implements HttpSessionListener {

    private static final ConcurrentHashMap<Integer, Set<HttpSession>> SESSIONS_BY_USER =
            new ConcurrentHashMap<>();

    public static void register(int userId, HttpSession session) {
        if (session == null) {
            return;
        }
        Set<HttpSession> userSessions = SESSIONS_BY_USER.computeIfAbsent(
                userId, k -> Collections.newSetFromMap(new ConcurrentHashMap<>()));
        userSessions.add(session);
    }

    public static void unregister(HttpSession session) {
        if (session == null) {
            return;
        }
        Object attr;
        try {
            attr = session.getAttribute(ServletUtil.SESSION_USER_ID);
        } catch (IllegalStateException ignored) {
            attr = null;
        }
        if (attr instanceof Integer userId) {
            Set<HttpSession> set = SESSIONS_BY_USER.get(userId);
            if (set != null) {
                set.remove(session);
                if (set.isEmpty()) {
                    SESSIONS_BY_USER.remove(userId, set);
                }
            }
            return;
        }
        // Fallback cleanup if attribute was already cleared or session invalidated
        SESSIONS_BY_USER.forEach((uid, set) -> {
            set.remove(session);
            if (set.isEmpty()) {
                SESSIONS_BY_USER.remove(uid, set);
            }
        });
    }

    public static int invalidateAllForUser(int userId) {
        Set<HttpSession> sessions = SESSIONS_BY_USER.remove(userId);
        if (sessions == null || sessions.isEmpty()) {
            return 0;
        }
        int invalidated = 0;
        for (HttpSession session : sessions) {
            try {
                session.invalidate();
                invalidated++;
            } catch (IllegalStateException ignored) {
                // Already invalidated or expired
            }
        }
        return invalidated;
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent se) {
        unregister(se.getSession());
    }
}
