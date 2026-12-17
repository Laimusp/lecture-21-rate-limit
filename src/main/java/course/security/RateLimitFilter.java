package course.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.filter.OncePerRequestFilter;

public class RateLimitFilter extends OncePerRequestFilter {
    private final ConcurrentHashMap<String, Integer> counts = new ConcurrentHashMap<>();
    private long resetAt;

    synchronized long retryAfter(String ip, long now) {
        if (now >= resetAt) {
            counts.clear();
            resetAt = now + 60;
        }
        if (counts.getOrDefault(ip, 0) >= 5) {
            return resetAt - now;
        }
        counts.merge(ip, 1, Integer::sum);
        return 0;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().equals("/actuator/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        long wait = retryAfter(request.getRemoteAddr(), Instant.now().getEpochSecond());
        if (wait > 0) {
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(wait));
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Too many requests\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
