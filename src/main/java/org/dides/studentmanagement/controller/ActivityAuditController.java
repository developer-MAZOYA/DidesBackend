package org.dides.studentmanagement.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
public class ActivityAuditController {
    private static final int PAGE_SIZE = 50;
    private final JdbcTemplate jdbc;

    public ActivityAuditController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Activity(String id, OffsetDateTime occurredAt, String actor, String role, String method,
                           String route, String target, int status, String detail) {}

    @GetMapping("/admin/activity")
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    public List<Activity> list(@RequestParam(defaultValue = "") String search,
                               @RequestParam(defaultValue = "") String method,
                               @RequestParam(defaultValue = "") String outcome,
                               @RequestParam(defaultValue = "9223372036854775807") long before) {
        return jdbc.query("""
                SELECT id, occurred_at, actor, actor_role, method, route, target, status, detail
                FROM system_activity
                WHERE id < ? AND strpos(lower(concat_ws(' ', actor, actor_role, route, target, detail)), lower(?)) > 0
                    AND (? = '' OR method = ?)
                    AND (? = '' OR (? = 'success' AND status < 400) OR (? = 'error' AND status >= 400))
                ORDER BY id DESC LIMIT ?
                """, (rs, row) -> new Activity(rs.getString("id"), rs.getObject("occurred_at", OffsetDateTime.class),
                        rs.getString("actor"), rs.getString("actor_role"), rs.getString("method"),
                        rs.getString("route"), rs.getString("target"), rs.getInt("status"), rs.getString("detail")),
                before, search.strip(), method, method, outcome, outcome, outcome, PAGE_SIZE);
    }
}
