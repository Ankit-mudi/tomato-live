package com.tomato.live.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class RateLimitFilter extends OncePerRequestFilter {

  private static final int MAX_REQUESTS_PER_MINUTE = 180;

  private static final class Window {
    final long epochMinute;
    final AtomicInteger count = new AtomicInteger(0);

    Window(long epochMinute) {
      this.epochMinute = epochMinute;
    }
  }

  private final Map<String, Window> windows = new ConcurrentHashMap<>();

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path.startsWith("/actuator") || path.startsWith("/docs") || path.startsWith("/v3/api-docs");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    long minute = Instant.now().getEpochSecond() / 60;
    String key = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";

    Window window =
        windows.compute(
            key,
            (k, current) -> {
              if (current == null || current.epochMinute != minute) {
                return new Window(minute);
              }
              return current;
            });

    int currentCount = window.count.incrementAndGet();
    response.setHeader("X-RateLimit-Limit", String.valueOf(MAX_REQUESTS_PER_MINUTE));
    response.setHeader(
        "X-RateLimit-Remaining", String.valueOf(Math.max(0, MAX_REQUESTS_PER_MINUTE - currentCount)));

    if (currentCount > MAX_REQUESTS_PER_MINUTE) {
      response.setStatus(429);
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.getWriter()
          .write("{\"code\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"Too many requests\"}");
      return;
    }

    filterChain.doFilter(request, response);
  }
}