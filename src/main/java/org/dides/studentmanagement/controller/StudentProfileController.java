package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.StudentProfile;
import org.dides.studentmanagement.repo.StudentProfileRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/student-profiles")
public class StudentProfileController {

    @Autowired
    private StudentProfileRepo studentRepo;

    @Autowired private org.dides.studentmanagement.repo.UserRepo users;
    @Autowired private org.dides.studentmanagement.repo.CoursesRepo courses;
    @Autowired private org.dides.studentmanagement.repo.AdmissionRepository admissions;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<List<Map<String, Object>>> getAll() {
        return ResponseEntity.ok(studentRepo.findAll().stream().filter(p -> p.getRegistrationNumber() != null).map(this::toView).toList());
    }

    @GetMapping("/directory")
    @PreAuthorize("hasAuthority('STUDENT_READ')")
    @Transactional(readOnly = true)
    public List<StudentDirectoryEntry> directory() {
        return studentRepo.findAll().stream().filter(p -> p.getRegistrationNumber() != null).map(profile -> {
            var account = profile.getUser();
            return new StudentDirectoryEntry(
                    profile.getRegistrationNumber(), account.getFirstname(), account.getLastname(),
                    profile.getCourse().getCourseName(), profile.getCurrentYear(),
                    profile.getCurrentSemester(), profile.getEnrolledAt());
        }).toList();
    }

    public record StudentDirectoryEntry(
            String registrationNumber, String firstname, String lastname, String programme,
            int yearOfStudy, int semester, LocalDate enrolledAt) {}

    @GetMapping("/by-registration/{regNo}")
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<?> byRegistrationNumber(@PathVariable String regNo) {
        return studentRepo.findByRegistrationNumber(regNo)
                .<ResponseEntity<?>>map(p -> ResponseEntity.ok(toView(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('STUDENT_CREATE')")
    @Transactional
    public ResponseEntity<?> create(@RequestBody StudentProfile profile) {
        if (profile.getUser() == null || profile.getUser().getId() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "user.id is required"));
        }
        if (profile.getCourse() == null || profile.getCourse().getId() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "course.id is required"));
        }
        if (studentRepo.findByUserId(profile.getUser().getId()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "This user already has a student profile"));
        }

        var user = users.findById(profile.getUser().getId())
                .filter(account -> account.getRole() == org.dides.studentmanagement.enums.Roles.STUDENT).orElse(null);
        var course = courses.findById(profile.getCourse().getId()).orElse(null);
        if (user == null || course == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Choose an existing student account and programme"));
        }
        profile.setUser(user);
        profile.setCourse(course);
        profile.setUuid(null);
        profile.setId(null);
        profile.setEnrolledAt(LocalDate.now());

        profile.setRegistrationNumber(null);
        profile.setCurrentYear(1);
        profile.setCurrentSemester(1);

        return ResponseEntity.ok(toView(studentRepo.save(profile)));
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAnyAuthority('STUDENT_CREATE', 'STUDENT_DELETE')")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> pending() {
        return studentRepo.findAll().stream()
                .filter(profile -> profile.getRegistrationNumber() == null).map(this::toView).toList();
    }

    @PutMapping("/pending/{id}")
    @PreAuthorize("hasAuthority('STUDENT_CREATE')")
    @Transactional
    public ResponseEntity<?> updatePending(@PathVariable Long id, @RequestBody ProgrammeInput input) {
        var profile = studentRepo.findForGrading(id).orElse(null);
        if (profile == null) return ResponseEntity.notFound().build();
        if (profile.getRegistrationNumber() != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Completed registrations cannot be edited here"));
        }
        var course = input.courseId() == null ? null : courses.findById(input.courseId()).orElse(null);
        if (course == null) return ResponseEntity.badRequest().body(Map.of("error", "Choose an existing programme"));
        profile.setCourse(course);
        return ResponseEntity.ok(toView(profile));
    }

    @DeleteMapping("/pending/{id}")
    @PreAuthorize("hasAuthority('STUDENT_DELETE')")
    @Transactional
    public ResponseEntity<?> deletePending(@PathVariable Long id) {
        var profile = studentRepo.findForGrading(id).orElse(null);
        if (profile == null) return ResponseEntity.notFound().build();
        if (profile.getRegistrationNumber() != null || admissions.findByPersonalInfoEmail(profile.getUser().getEmail())
                .filter(admission -> admission.getStatus() == org.dides.studentmanagement.enums.AdmissionStatus.CONFIRMED).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Profiles linked to confirmed admissions or completed registrations must be retained"));
        }
        studentRepo.delete(profile);
        studentRepo.flush();
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<?> linkedRecord() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "This student profile is already linked to college records"));
    }

    public record ProgrammeInput(Long courseId) {}

    private Map<String, Object> toView(StudentProfile p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("registrationNumber", p.getRegistrationNumber());
        m.put("firstname", p.getUser() != null ? p.getUser().getFirstname() : null);
        m.put("lastname", p.getUser() != null ? p.getUser().getLastname() : null);
        m.put("programme", p.getCourse() != null ? p.getCourse().getCourseName() : null);
        m.put("userId", p.getUser() != null ? p.getUser().getId() : null);
        m.put("courseId", p.getCourse() != null ? p.getCourse().getId() : null);
        m.put("currentYear", p.getCurrentYear());
        m.put("currentSemester", p.getCurrentSemester());
        m.put("enrolledAt", p.getEnrolledAt());
        return m;
    }
}
