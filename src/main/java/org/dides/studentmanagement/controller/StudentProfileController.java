package org.dides.studentmanagement.controller;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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

    @PersistenceContext
    private EntityManager em;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<List<Map<String, Object>>> getAll() {
        return ResponseEntity.ok(studentRepo.findAll().stream().map(this::toView).toList());
    }

    @GetMapping("/by-registration/{regNo}")
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<?> byRegistrationNumber(@PathVariable String regNo) {
        return studentRepo.findByRegistrationNumber(regNo)
                .<ResponseEntity<?>>map(p -> ResponseEntity.ok(toView(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('USER_CREATE')")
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

        profile.setId(null);
        profile.setEnrolledAt(LocalDate.now());

        Number seq = (Number) em.createNativeQuery("SELECT nextval('student_registration_seq')")
                .getSingleResult();
        profile.setRegistrationNumber(
                String.format("DIDES-%05d-%d", seq.longValue(), profile.getEnrolledAt().getYear()));

        return ResponseEntity.ok(toView(studentRepo.save(profile)));
    }

    private Map<String, Object> toView(StudentProfile p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("registrationNumber", p.getRegistrationNumber());
        m.put("userId", p.getUser() != null ? p.getUser().getId() : null);
        m.put("courseId", p.getCourse() != null ? p.getCourse().getId() : null);
        m.put("currentYear", p.getCurrentYear());
        m.put("currentSemester", p.getCurrentSemester());
        m.put("enrolledAt", p.getEnrolledAt());
        return m;
    }
}
