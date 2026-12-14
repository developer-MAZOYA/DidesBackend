package org.dides.studentmanagement.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.dides.studentmanagement.model.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.Map;
import java.util.stream.Collectors;

final class ActivityAuditFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;

    ActivityAuditFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        var principal = authentication != null && authentication.getPrincipal() instanceof UserPrincipal user
                ? user : null;
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            record(request, principal, status);
        }
    }

    private void record(HttpServletRequest request, UserPrincipal principal, int status) {
        String method = request.getMethod();
        if ("OPTIONS".equals(method)) return;
        String route = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (route == null || "/error".equals(route) || "/**".equals(route)) {
            if (status != 401 && status != 403) return;
            route = "Request denied before routing";
        }
        if (route.startsWith("/v3/api-docs") || route.startsWith("/swagger-ui")) return;
        String actor = principal == null ? (String) request.getAttribute("audit.actor") : principal.getUsername();
        String role = principal == null ? (String) request.getAttribute("audit.role") : principal.getRole().name();
        String target = null;
        if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables) {
            target = variables.entrySet().stream()
                    .filter(entry -> String.valueOf(entry.getValue()).matches("[0-9]{1,20}"))
                    .map(entry -> entry.getKey() + "=" + entry.getValue())
                    .collect(Collectors.joining(", "));
        }
        try {
            jdbc.update("""
                    INSERT INTO system_activity(actor, actor_role, method, route, target, status, detail)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, actor, role, method, route, target, status, request.getAttribute("audit.detail"));
        } catch (RuntimeException ex) {
            logger.error("Could not persist system activity for " + method + " " + route, ex);
        }
    }
}
