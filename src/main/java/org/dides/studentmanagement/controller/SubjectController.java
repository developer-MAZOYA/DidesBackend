package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.Subject;
import org.dides.studentmanagement.repo.SubjectRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/subjects")
public class SubjectController {

    @Autowired private SubjectRepo subjectRepo;

    @GetMapping("/course/{courseId}")
    public ResponseEntity<List<Subject>> getByCourse(@PathVariable Long courseId) {
        return ResponseEntity.ok(subjectRepo.findByCourseCourseId(courseId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<?> create(@RequestBody Subject subject) {
        try {
            return ResponseEntity.ok(subjectRepo.save(subject));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        subjectRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
