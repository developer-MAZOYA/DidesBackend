package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.Assessment;
import org.dides.studentmanagement.repo.AssessmentRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/assessments")
public class AssessmentController {

    @Autowired private AssessmentRepo assessmentRepo;

    @GetMapping("/subject/{subjectId}")
    public ResponseEntity<List<Assessment>> getBySubject(@PathVariable Long subjectId) {
        return ResponseEntity.ok(assessmentRepo.findBySubjectId(subjectId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<?> create(@RequestBody Assessment assessment) {
        try {
            return ResponseEntity.ok(assessmentRepo.save(assessment));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
