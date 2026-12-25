package com.splitsphere.servlet;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.NotificationDtos;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.service.notification.NotificationService;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Handles M8 in-app notification endpoints under /api/v1/notifications/*.
 *   GET   /api/v1/notifications
 *   GET   /api/v1/notifications/unread-count
 *   PATCH /api/v1/notifications/{notificationId}/read
 *   PATCH /api/v1/notifications/read-all
 */
@WebServlet(name = "NotificationServlet", urlPatterns = {
        "/api/v1/notifications",
        "/api/v1/notifications/*"
})
public class NotificationServlet extends HttpServlet {

    private final NotificationService notificationService = new NotificationService();

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if ("PATCH".equalsIgnoreCase(req.getMethod())) {
            doPatch(req, resp);
            return;
        }
        super.service(req, resp);
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String[] parts = splitPath(req.getPathInfo());
        try {
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            if (parts.length == 0) {
                boolean unreadOnly = "true".equalsIgnoreCase(req.getParameter("unreadOnly"));
                String type = req.getParameter("type");
                int page = parseIntParam(req.getParameter("page"), 1, "page");
                int size = parseIntParam(req.getParameter("size"), 20, "size");

                NotificationDtos.NotificationPageResponse result =
                        notificationService.listNotifications(userId, unreadOnly, type, page, size);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Notifications retrieved.", result));
                return;
            }

            if (parts.length == 1 && "unread-count".equals(parts[0])) {
                NotificationDtos.UnreadCountResponse result = notificationService.getUnreadCount(userId);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Unread notification count retrieved.", result));
                return;
            }

            throw new NotFoundException("endpoint", "NOT_FOUND", "Notification endpoint not found.");
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private void doPatch(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String[] parts = splitPath(req.getPathInfo());
        try {
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            if (parts.length == 1 && "read-all".equals(parts[0])) {
                NotificationDtos.MarkAllReadResponse result = notificationService.markAllAsRead(userId);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("All notifications marked as read.", result));
                return;
            }

            if (parts.length == 2 && "read".equals(parts[1])) {
                int notificationId = ServletUtil.parsePositiveInt(parts[0], "notificationId");
                NotificationDtos.NotificationItem result = notificationService.markAsRead(userId, notificationId);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Notification marked as read.", result));
                return;
            }

            throw new NotFoundException("endpoint", "NOT_FOUND", "Notification endpoint not found.");
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private int parseIntParam(String raw, int defaultVal, String field) {
        if (raw == null || raw.isBlank()) {
            return defaultVal;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(field, "INVALID_INTEGER", field + " must be a valid integer.");
        }
    }

    private String[] splitPath(String pathInfo) {
        if (pathInfo == null || pathInfo.isBlank() || "/".equals(pathInfo)) {
            return new String[0];
        }
        String trimmed = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/");
    }
}
