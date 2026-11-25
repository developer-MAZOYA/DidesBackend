package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.AssessmentResult;
import org.dides.studentmanagement.repo.AssessmentResultRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/assessment-results")
public class AssessmentResultController {

    @Autowired private AssessmentResultRepo resultRepo;

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<?> create(@RequestBody AssessmentResult result) {
        return ResponseEntity.ok(resultRepo.save(result));
    }

    @GetMapping("/assessment/{assessmentId}")
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<List<AssessmentResult>> getByAssessment(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(resultRepo.findByAssessmentId(assessmentId));
    }
}
