package org.dides.studentmanagement.controller;

import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.model.Assessment;
import org.dides.studentmanagement.model.Subject;
import org.dides.studentmanagement.repo.AssessmentRepo;
import org.dides.studentmanagement.repo.AssessmentResultRepo;
import org.dides.studentmanagement.repo.SubjectRepo;
import org.dides.studentmanagement.service.AnnualRegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/assessments")
@RequiredArgsConstructor
public class AssessmentController {
    private final AssessmentRepo assessments;
    private final SubjectRepo subjects;
    private final AssessmentResultRepo marks;
    private final AnnualRegistrationService registration;

    @GetMapping("/subject/{subjectId}")
    public List<Assessment> getBySubject(@PathVariable Long subjectId) {
        return assessments.findBySubjectId(subjectId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    @Transactional
    public Assessment create(@RequestBody Assessment input) {
        if (input.getSubject() == null || input.getSubject().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a subject");
        }
        var subject = lockSubject(input.getSubject().getId());
        var assessment = new Assessment();
        assessment.setSubject(subject);
        return saveFields(assessment, input);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Transactional
    public Assessment update(@PathVariable Long id, @RequestBody Assessment input) {
        var assessment = lockedAssessment(id);
        if (marks.existsByAssessmentId(id) && (!Objects.equals(input.getType(), assessment.getType())
                || !Objects.equals(input.getDateGiven(), assessment.getDateGiven())
                || input.getMaxScore() != assessment.getMaxScore() || input.getWeight() != assessment.getWeight())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only the assessment name can change after marks are recorded");
        }
        return saveFields(assessment, input);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        var assessment = lockedAssessment(id);
        if (marks.existsByAssessmentId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An assessment with recorded marks must be retained");
        }
        assessments.delete(assessment);
        return ResponseEntity.noContent().build();
    }

    private Assessment lockedAssessment(Long id) {
        Long subjectId = assessments.findSubjectId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        lockSubject(subjectId);
        return assessments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    private Subject lockSubject(Long id) {
        return subjects.lockForCurriculum(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
    }

    private Assessment saveFields(Assessment assessment, Assessment input) {
        String name = input.getName() == null ? "" : input.getName().strip();
        if (name.isEmpty() || name.length() > 180 || input.getType() == null
                || !Set.of("TEST", "EXAM", "ASSIGNMENT", "PRACTICAL").contains(input.getType())
                || input.getDateGiven() == null
                || !Double.isFinite(input.getMaxScore()) || input.getMaxScore() <= 0
                || !Double.isFinite(input.getWeight()) || input.getWeight() <= 0 || input.getWeight() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a name, assessment type, date, maximum score and valid weight");
        }
        int year = registration.academicYear(input.getDateGiven());
        double weight = assessments.findBySubjectId(assessment.getSubject().getId()).stream()
                .filter(existing -> !existing.getId().equals(assessment.getId()))
                .filter(existing -> existing.getDateGiven() != null && registration.academicYear(existing.getDateGiven()) == year)
                .mapToDouble(Assessment::getWeight).sum();
        if (weight + input.getWeight() > 1.000001) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment weights for the academic year cannot exceed 100%");
        }
        assessment.setName(name);
        assessment.setType(input.getType());
        assessment.setDateGiven(input.getDateGiven());
        assessment.setMaxScore(input.getMaxScore());
        assessment.setWeight(input.getWeight());
        return assessments.save(assessment);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("error", error.getReason()));
    }
}
