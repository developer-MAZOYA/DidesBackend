package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.AssessmentResult;
import org.dides.studentmanagement.repo.AssessmentResultRepo;
import org.dides.studentmanagement.repo.AssessmentRepo;
import org.dides.studentmanagement.repo.StudentProfileRepo;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/assessment-results")
public class AssessmentResultController {

    @Autowired private AssessmentResultRepo resultRepo;
    @Autowired private AssessmentRepo assessmentRepo;
    @Autowired private org.dides.studentmanagement.repo.SubjectRepo subjects;
    @Autowired private StudentProfileRepo studentRepo;

    @Autowired private org.dides.studentmanagement.service.SemesterScoreService semesters;
    @Autowired private org.dides.studentmanagement.service.AnnualRegistrationService registration;
    @Autowired private org.dides.studentmanagement.repo.UserRepo users;

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ACADEMIC_MANAGE', 'SCORE_ASSIGNED')")
    @Transactional
    public ResponseEntity<?> create(@RequestBody AssessmentResult input, org.springframework.security.core.Authentication auth) {
        if (input.getStudent() == null || input.getStudent().getId() == null
                || input.getAssessment() == null || input.getAssessment().getId() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Select a student and assessment"));
        }
        var student = studentRepo.findForGrading(input.getStudent().getId()).orElse(null);
        var subjectId = assessmentRepo.findSubjectId(input.getAssessment().getId()).orElse(null);
        if (subjectId == null || subjects.lockForCurriculum(subjectId).isEmpty()) return ResponseEntity.notFound().build();
        var assessment = assessmentRepo.findById(input.getAssessment().getId()).orElse(null);
        if (student == null || assessment == null) return ResponseEntity.notFound().build();
        if (!student.getCourse().getId().equals(assessment.getSubject().getCourse().getId())) {
            return ResponseEntity.badRequest().body(Map.of("error", "The subject is outside the student's programme"));
        }
        int year = assessmentYear(assessment);
        if (!lecturerCanAccess(auth, assessment, student, year)) {
            return ResponseEntity.status(403).body(Map.of("error", "Choose an assigned subject and a currently registered student in its year of study"));
        }
        semesters.requireOpen(year, assessment.getSubject().getSemester());
        double score = input.getScoreObtained();
        if (!Double.isFinite(score) || score < 0 || score > assessment.getMaxScore()) {
            return ResponseEntity.badRequest().body(Map.of("error", "The score is outside the assessment range"));
        }
        AssessmentResult result = resultRepo.findFirstByStudentIdAndAssessmentIdOrderByIdDesc(
                student.getId(), assessment.getId()).orElseGet(AssessmentResult::new);
        result.setStudent(student);
        result.setAssessment(assessment);
        result.setScoreObtained(score);
        return ResponseEntity.ok(resultRepo.save(result));
    }

    @GetMapping("/assessment/{assessmentId}/student/{studentId}")
    @PreAuthorize("hasAnyAuthority('ACADEMIC_MANAGE', 'SCORE_ASSIGNED')")
    @Transactional(readOnly = true)
    public Map<String, Double> getScore(@PathVariable Long assessmentId, @PathVariable Long studentId,
                                       org.springframework.security.core.Authentication auth) {
        var assessment = assessmentRepo.findById(assessmentId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        var student = studentRepo.findById(studentId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        if (!lecturerCanAccess(auth, assessment, student, assessmentYear(assessment))) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        }
        return resultRepo.findFirstByStudentIdAndAssessmentIdOrderByIdDesc(studentId, assessmentId)
                .map(result -> Map.of("score", result.getScoreObtained()))
                .orElseGet(Map::of);
    }

    private int assessmentYear(org.dides.studentmanagement.model.Assessment assessment) {
        return assessment.getDateGiven() == null ? registration.academicYear()
                : registration.academicYear(assessment.getDateGiven());
    }

    private boolean lecturerCanAccess(org.springframework.security.core.Authentication auth,
                                      org.dides.studentmanagement.model.Assessment assessment,
                                      org.dides.studentmanagement.model.StudentProfile student, int year) {
        if (auth.getAuthorities().stream().noneMatch(authority -> authority.getAuthority().equals("SCORE_ASSIGNED"))) {
            return true;
        }
        var lecturer = users.findByEmail(auth.getName());
        var subject = assessment.getSubject();
        return lecturer != null && year == registration.academicYear()
                && semesters.assigned(lecturer.getId(), subject.getId(), year)
                && registration.isRegistered(student.getId()) && student.getCurrentYear() == subject.getYearOfStudy()
                && student.getCourse().getId().equals(subject.getCourse().getId());
    }

    @GetMapping("/assessment/{assessmentId}")
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public ResponseEntity<List<AssessmentResult>> getByAssessment(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(resultRepo.findByAssessmentId(assessmentId));
    }
}
