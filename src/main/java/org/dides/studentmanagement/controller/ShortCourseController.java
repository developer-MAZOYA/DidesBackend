package org.dides.studentmanagement.controller;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.service.AnnualRegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/short-courses")
@RequiredArgsConstructor
public class ShortCourseController {
    private static final String AVAILABLE = """
            c.active = true AND c.is_free = true
            AND (c.course_type = 'SHORT' OR (c.course_type = 'VETA' AND lower(c.nature_of_course) = 'short'))
            """;
    private final JdbcTemplate db;
    private final AnnualRegistrationService registration;

    @GetMapping("/mine")
    @PreAuthorize("hasRole('STUDENT')")
    public List<Map<String, Object>> mine(Principal principal) {
        int year = registration.academicYear();
        long student = registeredStudent(principal);
        return db.queryForList("""
                SELECT c.id, c.course_name, e.enrolled_at, e.completed_at
                FROM courses c LEFT JOIN short_course_enrolment e ON e.course_id = c.id
                AND e.student_id = ? AND e.academic_year = ?
                WHERE e.student_id IS NOT NULL OR (
                """ + AVAILABLE + ") ORDER BY c.course_name", student, year);
    }

    @PutMapping("/mine/{courseId}")
    @PreAuthorize("hasRole('STUDENT')")
    public void enrol(@PathVariable long courseId, Principal principal) {
        long student = registeredStudent(principal);
        int saved = db.update("""
                INSERT INTO short_course_enrolment (student_id, course_id, academic_year)
                SELECT ?, c.id, ? FROM courses c WHERE c.id = ? AND
                """ + AVAILABLE + " ON CONFLICT DO NOTHING", student, registration.academicYear(), courseId);
        if (saved == 0 && !Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM short_course_enrolment
                WHERE student_id = ? AND course_id = ? AND academic_year = ?)
                """, Boolean.class, student, courseId, registration.academicYear()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This free short course is unavailable");
        }
    }

    @GetMapping("/enrolments")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public List<Map<String, Object>> enrolments() {
        return db.queryForList("""
                SELECT e.course_id, e.student_id, e.completed_at, c.course_name,
                       p.registration_number, u.firstname, u.lastname, e.academic_year
                FROM short_course_enrolment e JOIN courses c ON c.id = e.course_id
                JOIN student_profiles p ON p.id = e.student_id JOIN users u ON u.id = p.user_id
                ORDER BY e.academic_year DESC, c.course_name, u.lastname
                """);
    }

    @PutMapping("/enrolments/{studentId}/{courseId}/{year}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void complete(@PathVariable long studentId, @PathVariable long courseId, @PathVariable int year, Principal principal) {
        db.update("""
                UPDATE short_course_enrolment SET completed_at = now(), completed_by = ?
                WHERE student_id = ? AND course_id = ? AND academic_year = ? AND completed_at IS NULL
                """, principal.getName(), studentId, courseId, year);
    }

    private long registeredStudent(Principal principal) {
        long student = registration.profile(principal.getName()).getId();
        if (!registration.isRegistered(student)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return student;
    }
}
