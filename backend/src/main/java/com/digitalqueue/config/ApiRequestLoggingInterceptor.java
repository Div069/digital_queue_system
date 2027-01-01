package com.digitalqueue.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class ApiRequestLoggingInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ApiRequestLoggingInterceptor.class);
    private static final String START_ATTR = "dq.api.startMs";
    private static final long SLOW_MS = 5_000L;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        if (path != null && path.startsWith("/api/")) {
            request.setAttribute(START_ATTR, System.currentTimeMillis());
            log.debug("{} {}", request.getMethod(), path);
        }
        return true;
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/")) {
            return;
        }
        Long start = (Long) request.getAttribute(START_ATTR);
        long elapsed = start != null ? System.currentTimeMillis() - start : -1L;
        int status = response.getStatus();
        String line = "{} {} status={} {}ms";
        if (ex != null) {
            log.error(line, request.getMethod(), path, status, elapsed, ex);
        } else if (status >= 500) {
            log.error("{} {} status={} {}ms (no exception propagated)", request.getMethod(), path, status, elapsed);
        } else if (elapsed >= SLOW_MS) {
            log.warn(line, request.getMethod(), path, status, elapsed);
        } else {
            log.debug(line, request.getMethod(), path, status, elapsed);
        }
    }
}