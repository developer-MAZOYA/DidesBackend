
package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.Subject;
import org.dides.studentmanagement.model.AdmissionCourses;
import org.dides.studentmanagement.repo.SubjectRepo;
import org.dides.studentmanagement.repo.CoursesRepo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/subjects")
public class SubjectController {

    @Autowired
    private SubjectRepo subjectRepo;

    @Autowired
    private CoursesRepo coursesRepo;

    @GetMapping("/course/{courseId}")
    public ResponseEntity<List<Subject>> getByCourse(
            @PathVariable Long courseId) {
        return ResponseEntity.ok(subjectRepo.findByCourseId(courseId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<?> create(@RequestBody Subject subject) {
        try {
            if (subject.getCourse() == null ||
                    subject.getCourse().getId() == null) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Course ID is required"));
            }

            Long courseId = subject.getCourse().getId();

            AdmissionCourses course = coursesRepo.findById(courseId)
                    .orElseThrow(() ->
                            new RuntimeException("Course not found: " + courseId));

            subject.setCourse(course);

            return ResponseEntity.ok(subjectRepo.save(subject));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        subjectRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
