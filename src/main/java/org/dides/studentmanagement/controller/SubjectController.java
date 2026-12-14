package org.dides.studentmanagement.controller;

import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.model.Subject;
import org.dides.studentmanagement.repo.AssessmentRepo;
import org.dides.studentmanagement.repo.AssessmentResultRepo;
import org.dides.studentmanagement.repo.CoursesRepo;
import org.dides.studentmanagement.repo.SubjectRepo;
import org.dides.studentmanagement.repo.SubjectResultRepo;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/subjects")
@RequiredArgsConstructor
public class SubjectController {
    private final SubjectRepo subjects;
    private final CoursesRepo courses;
    private final AssessmentResultRepo marks;
    private final SubjectResultRepo grades;
    private final AssessmentRepo assessments;

    @GetMapping("/course/{courseId}")
    public List<Subject> getByCourse(@PathVariable Long courseId) {
        return subjects.findByCourseId(courseId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public Subject create(@RequestBody Subject input) {
        if (input.getCourse() == null || input.getCourse().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a programme");
        }
        var course = courses.findById(input.getCourse().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Programme not found"));
        var subject = new Subject();
        subject.setCourse(course);
        applyFields(subject, input);
        return subjects.save(subject);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Transactional
    public Subject update(@PathVariable Long id, @RequestBody Subject input) {
        var subject = lockedSubject(id);
        if ((subject.getYearOfStudy() != input.getYearOfStudy()
                || subject.getSemester() != input.getSemester() || subject.getCredits() != input.getCredits())
                && (marks.existsByAssessmentSubjectId(id) || grades.existsBySubjectId(id))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Credits, study year and semester are locked once marks or grades exist");
        }
        applyFields(subject, input);
        return subjects.save(subject);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        var subject = lockedSubject(id);
        if (grades.existsBySubjectId(id) || !assessments.findBySubjectId(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Remove unused assessments first. Subjects with results must be retained");
        }
        subjects.delete(subject);
        return ResponseEntity.noContent().build();
    }

    private Subject lockedSubject(Long id) {
        return subjects.lockForCurriculum(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found"));
    }

    private void applyFields(Subject subject, Subject input) {
        String name = input.getName() == null ? "" : input.getName().strip();
        String code = input.getCode() == null ? "" : input.getCode().strip();
        if (name.isEmpty() || name.length() > 180 || code.isEmpty() || code.length() > 30
                || input.getCredits() < 1 || input.getYearOfStudy() < 1
                || input.getSemester() < 1 || input.getSemester() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid subject name, code, credits, year and semester");
        }
        subject.setName(name);
        subject.setCode(code);
        subject.setCredits(input.getCredits());
        subject.setYearOfStudy(input.getYearOfStudy());
        subject.setSemester(input.getSemester());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("error", error.getReason()));
    }
}
