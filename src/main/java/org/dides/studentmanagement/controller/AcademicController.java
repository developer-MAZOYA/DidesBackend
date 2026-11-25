package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.dides.studentmanagement.service.AcademicService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/academic")
public class AcademicController {

    @Autowired private StudentProfileRepo studentRepo;
    @Autowired private SubjectRepo subjectRepo;
    @Autowired private AssessmentResultRepo assessmentResultRepo;
    @Autowired private SubjectResultRepo subjectResultRepo;
    @Autowired private AcademicService academicService;
    @Autowired private UserRepo userRepo;

    /** Returns the student profile if it exists, empty otherwise. */
    private Optional<StudentProfile> currentStudent(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            return Optional.empty();
        }
        Users user = userRepo.findByEmail(auth.getName());
        if (user == null) {
            return Optional.empty();
        }
        return studentRepo.findByUserId(user.getId());
    }

    @GetMapping("/my-subjects")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getMySubjects(Authentication auth) {
        Optional<StudentProfile> opt = currentStudent(auth);
        if (opt.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        StudentProfile student = opt.get();
        return ResponseEntity.ok(subjectRepo.findByCourseCourseIdAndYearOfStudyAndSemester(
                student.getCourse().getCourseId(),
                student.getCurrentYear(),
                student.getCurrentSemester()));
    }

    @GetMapping("/results")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getMyResults(Authentication auth) {
        Optional<StudentProfile> opt = currentStudent(auth);
        if (opt.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        StudentProfile student = opt.get();
        return ResponseEntity.ok(subjectResultRepo.findByStudentIdAndAcademicYearAndSemester(
                student.getId(),
                LocalDate.now().getYear(),
                student.getCurrentSemester()));
    }

    @GetMapping("/gpa")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getMyGpa(Authentication auth) {
        Optional<StudentProfile> opt = currentStudent(auth);
        if (opt.isEmpty()) {
            return ResponseEntity.ok(Map.of(
                    "semesterGpa", 0.0,
                    "cumulativeGpa", 0.0,
                    "semester", 1,
                    "year", LocalDate.now().getYear(),
                    "enrolled", false
            ));
        }
        StudentProfile student = opt.get();
        return ResponseEntity.ok(Map.of(
                "semesterGpa", academicService.calculateSemesterGpa(
                        student.getId(), LocalDate.now().getYear(), student.getCurrentSemester()),
                "cumulativeGpa", academicService.calculateCumulativeGpa(student.getId()),
                "semester", student.getCurrentSemester(),
                "year", student.getCurrentYear(),
                "enrolled", true
        ));
    }

    @PostMapping("/calculate/{subjectId}")
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<?> calculateResult(
            @PathVariable Long subjectId,
            @RequestParam Long studentId,
            @RequestParam int year,
            @RequestParam int semester) {
        StudentProfile student = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student profile not found"));
        Subject subject = subjectRepo.findById(subjectId)
                .orElseThrow(() -> new RuntimeException("Subject not found"));
        return ResponseEntity.ok(
                academicService.calculateSubjectResult(student, subject, year, semester));
    }
}
