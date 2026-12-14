package org.dides.studentmanagement.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.repo.CoursesRepo;
import org.dides.studentmanagement.repo.SubjectRepo;
import org.dides.studentmanagement.repo.UserRepo;
import org.dides.studentmanagement.service.AnnualRegistrationService;
import org.dides.studentmanagement.service.SemesterScoreService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {
    private final JdbcTemplate db;
    private final AnnualRegistrationService registration;
    private final SemesterScoreService semesters;
    private final SubjectRepo subjects;
    private final CoursesRepo courses;
    private final UserRepo users;

    @GetMapping("/academic")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public Map<String, Object> academic() {
        int year = registration.academicYear();
        return Map.of("year", year, "semester1", semesters.isOpen(year, 1), "semester2", semesters.isOpen(year, 2),
                "lecturers", db.queryForList("SELECT id, email FROM users WHERE role = 'LECTURER' ORDER BY email"),
                "assignments", db.queryForList("""
                    SELECT l.lecturer_id, l.subject_id, u.email, s.name, s.code, c.course_name
                    FROM lecturer_subject l JOIN users u ON u.id = l.lecturer_id
                    JOIN subjects s ON s.id = l.subject_id JOIN courses c ON c.id = s.course_id
                    WHERE l.academic_year = ? ORDER BY c.course_name, s.name, u.email
                    """, year),
                "timetables", db.queryForList("""
                    SELECT t.course_id, c.course_name, t.year_of_study, t.semester, t.kind, t.published_at
                    FROM programme_timetable t JOIN courses c ON c.id = t.course_id
                    WHERE t.academic_year = ? ORDER BY c.course_name, t.year_of_study, t.semester, t.kind
                    """, year));
    }

    @PutMapping("/academic/semesters/{semester}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    @Transactional
    public void semester(@PathVariable int semester, @RequestBody SemesterInput input, Principal principal) {
        semesters.setOpen(registration.academicYear(), semester, input.open(), principal.getName());
    }

    public record SemesterInput(boolean open) {}

    @PutMapping("/academic/lecturers/{lecturerId}/subjects/{subjectId}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void assign(@PathVariable long lecturerId, @PathVariable long subjectId) {
        if (users.findById(lecturerId).filter(user -> user.getRole().name().equals("LECTURER")).isEmpty()
                || !subjects.existsById(subjectId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a lecturer and subject");
        }
        db.update("INSERT INTO lecturer_subject VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                lecturerId, subjectId, registration.academicYear());
    }

    @DeleteMapping("/academic/lecturers/{lecturerId}/subjects/{subjectId}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void unassign(@PathVariable long lecturerId, @PathVariable long subjectId) {
        db.update("DELETE FROM lecturer_subject WHERE lecturer_id = ? AND subject_id = ? AND academic_year = ?",
                lecturerId, subjectId, registration.academicYear());
    }

    @GetMapping("/lecturer/subjects")
    @PreAuthorize("hasAuthority('SCORE_ASSIGNED')")
    public List<Map<String, Object>> lecturerSubjects(Principal principal) {
        int year = registration.academicYear();
        return db.queryForList("""
                SELECT s.id, s.name, s.code, s.semester, s.year_of_study, c.course_name,
                  COALESCE(e.open, false) AS open
                FROM lecturer_subject l JOIN subjects s ON s.id = l.subject_id
                JOIN courses c ON c.id = s.course_id LEFT JOIN semester_score_entry e
                  ON e.academic_year = l.academic_year AND e.semester = s.semester
                WHERE l.lecturer_id = ? AND l.academic_year = ? ORDER BY c.course_name, s.name
                """, users.findByEmail(principal.getName()).getId(), year);
    }

    @GetMapping("/lecturer/subjects/{subjectId}/assessments")
    @PreAuthorize("hasAuthority('SCORE_ASSIGNED')")
    public List<Map<String, Object>> lecturerAssessments(@PathVariable long subjectId, Principal principal) {
        int year = registration.academicYear();
        if (!semesters.assigned(users.findByEmail(principal.getName()).getId(), subjectId, year)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return db.queryForList("""
                SELECT id, name, max_score AS "maxScore", date_given AS "dateGiven" FROM assessments
                WHERE subject_id = ? AND (date_given IS NULL OR date_given >= ? AND date_given < ?)
                ORDER BY date_given, name
                """, subjectId, registration.yearStart(year), registration.yearStart(year + 1));
    }

    @GetMapping("/lecturer/subjects/{subjectId}/roster")
    @PreAuthorize("hasAuthority('SCORE_ASSIGNED')")
    public List<Map<String, Object>> roster(@PathVariable long subjectId, Principal principal) {
        int year = registration.academicYear();
        if (!semesters.assigned(users.findByEmail(principal.getName()).getId(), subjectId, year)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return db.queryForList("""
                SELECT p.id, p.registration_number, u.firstname, u.lastname
                FROM subjects s JOIN student_profiles p ON p.course_id = s.course_id AND p.current_year = s.year_of_study
                JOIN users u ON u.id = p.user_id
                JOIN student_annual_registration r ON r.student_id = p.id
                WHERE s.id = ? AND r.academic_year = ? AND r.completed_at IS NOT NULL
                ORDER BY p.registration_number
                """, subjectId, year);
    }

    @GetMapping("/accommodation")
    @PreAuthorize("hasAuthority('ACCOMMODATION_MANAGE')")
    public List<Map<String, Object>> accommodation() {
        return db.queryForList("""
                SELECT p.id, p.registration_number, u.firstname, u.lastname, c.course_name, a.room, a.bed
                FROM student_profiles p JOIN users u ON u.id = p.user_id JOIN courses c ON c.id = p.course_id
                JOIN student_annual_registration r ON r.student_id = p.id
                LEFT JOIN accommodation_assignment a ON a.student_id = p.id AND a.academic_year = r.academic_year
                WHERE r.academic_year = ? AND r.completed_at IS NOT NULL
                ORDER BY p.registration_number
                """, registration.academicYear());
    }

    public record RoomInput(String room, String bed) {}

    @PutMapping("/accommodation/{studentId}")
    @PreAuthorize("hasAuthority('ACCOMMODATION_MANAGE')")
    public void assignRoom(@PathVariable long studentId, @RequestBody RoomInput input, Principal principal) {
        int year = registration.academicYear();
        if (!registration.isRegistered(studentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete annual student registration before assigning a room");
        }
        String room = identifier(input.room(), 80);
        String bed = identifier(input.bed(), 40);
        try {
            db.update("""
                    INSERT INTO accommodation_assignment (student_id, academic_year, room, bed, assigned_by)
                    VALUES (?, ?, ?, ?, ?) ON CONFLICT (student_id, academic_year)
                    DO UPDATE SET room = excluded.room, bed = excluded.bed, assigned_by = excluded.assigned_by
                    """, studentId, year, room, bed, principal.getName());
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This room and bed are already assigned");
        }
    }

    private String identifier(String input, int max) {
        if (input == null || input.isBlank() || input.strip().length() > max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid room and bed identifier");
        }
        return input.strip().toUpperCase(Locale.ROOT);
    }

    @DeleteMapping("/accommodation/{studentId}")
    @PreAuthorize("hasAuthority('ACCOMMODATION_MANAGE')")
    public void releaseRoom(@PathVariable long studentId) {
        db.update("DELETE FROM accommodation_assignment WHERE student_id = ? AND academic_year = ?",
                studentId, registration.academicYear());
    }

    @PostMapping(path = "/academic/timetables", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void publishTimetable(@RequestParam long course, @RequestParam int yearOfStudy, @RequestParam int semester,
                                 @RequestParam String kind, @RequestParam MultipartFile file, Principal principal) throws IOException {
        if (!courses.existsById(course) || yearOfStudy < 1 || (semester != 1 && semester != 2)
                || !List.of("TEACHING", "EXAM").contains(kind) || file.getSize() > 2 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a programme, study year, semester, timetable type and PDF up to 2 MB");
        }
        byte[] content = file.getBytes();
        if (content.length < 5 || !new String(content, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a PDF timetable");
        }
        db.update("""
                INSERT INTO programme_timetable
                    (course_id, academic_year, year_of_study, semester, kind, document, published_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (course_id, academic_year, year_of_study, semester, kind)
                DO UPDATE SET document = excluded.document, published_by = excluded.published_by, published_at = now()
                """, course, registration.academicYear(), yearOfStudy, semester, kind, content, principal.getName());
    }

    @DeleteMapping("/academic/timetables")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void unpublishTimetable(@RequestParam long course, @RequestParam int yearOfStudy,
                                   @RequestParam int semester, @RequestParam String kind) {
        db.update("""
                DELETE FROM programme_timetable WHERE course_id = ? AND academic_year = ?
                AND year_of_study = ? AND semester = ? AND kind = ?
                """, course, registration.academicYear(), yearOfStudy, semester, kind);
    }

    @GetMapping("/student/accommodation")
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public Map<String, Object> studentRoom(Principal principal) {
        var student = registration.profile(principal.getName());
        requireRegistered(student.getId());
        return db.queryForList("""
                SELECT room, bed FROM accommodation_assignment WHERE student_id = ? AND academic_year = ?
                """, student.getId(), registration.academicYear()).stream().findFirst().orElseGet(Map::of);
    }

    @GetMapping("/student/timetables")
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> studentTimetables(Principal principal) {
        var student = registration.profile(principal.getName());
        requireRegistered(student.getId());
        return db.queryForList("""
                SELECT kind, semester, published_at FROM programme_timetable
                WHERE course_id = ? AND academic_year = ? AND year_of_study = ? ORDER BY semester, kind
                """, student.getCourse().getId(), registration.academicYear(), student.getCurrentYear());
    }

    @GetMapping("/student/timetables/{semester}/{kind}")
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(@PathVariable int semester, @PathVariable String kind, Principal principal) {
        var student = registration.profile(principal.getName());
        requireRegistered(student.getId());
        if (!List.of("TEACHING", "EXAM").contains(kind)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return db.query("""
                SELECT document FROM programme_timetable WHERE course_id = ? AND academic_year = ?
                AND year_of_study = ? AND semester = ? AND kind = ?
                """, (rs, row) -> rs.getBytes(1), student.getCourse().getId(), registration.academicYear(),
                student.getCurrentYear(), semester, kind).stream().findFirst()
                .map(content -> ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                        .header("Content-Disposition", "attachment; filename=timetable.pdf")
                        .header("X-Content-Type-Options", "nosniff").header("Cache-Control", "no-store").body(content))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private void requireRegistered(Long studentId) {
        if (!registration.isRegistered(studentId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
