package com.jalsetu.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Process-local abuse protection for public authentication and report creation endpoints. */
@Component
public class SensitiveEndpointRateLimit implements HandlerInterceptor {
    private static final long WINDOW_MS = 60_000;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong calls = new AtomicLong();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod())) return true;
        String path = request.getRequestURI();
        int limit = switch (path) {
            case "/api/auth/login" -> 10;
            case "/api/auth/register", "/api/auth/forgot-password", "/api/auth/reset-password" -> 5;
            case "/api/reports" -> 20;
            default -> 0;
        };
        if (limit == 0) return true;

        String key = request.getRemoteAddr() + ':' + path;
        long now = System.currentTimeMillis();
        AtomicBoolean reject = new AtomicBoolean();
        windows.compute(key, (ignored, existing) -> {
            if (existing == null || now - existing.startedAt >= WINDOW_MS) return new Window(now, 1);
            existing.count++;
            reject.set(existing.count > limit);
            return existing;
        });
        if (calls.incrementAndGet() % 1024 == 0) windows.entrySet().removeIf(e -> now - e.getValue().startedAt >= WINDOW_MS);
        if (!reject.get()) return true;

        response.setStatus(429);
        response.setContentType("application/json");
        response.getWriter().write("{\"success\":false,\"message\":\"Too many requests. Try again shortly.\"}");
        return false;
    }

    private static final class Window {
        private final long startedAt;
        private int count;
        private Window(long startedAt, int count) { this.startedAt = startedAt; this.count = count; }
    }
}
