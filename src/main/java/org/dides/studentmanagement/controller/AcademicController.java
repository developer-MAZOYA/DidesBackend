package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.dides.studentmanagement.service.AcademicService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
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
    @Autowired private org.dides.studentmanagement.service.SemesterScoreService semesters;
    @Autowired private UserRepo userRepo;
    @Autowired private org.dides.studentmanagement.service.AnnualRegistrationService registration;

    /** Returns the student profile if it exists, empty otherwise. */
    private Optional<StudentProfile> currentStudent(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            return Optional.empty();
        }
        Users user = userRepo.findByEmail(auth.getName());
        if (user == null) {
            return Optional.empty();
        }
        var profile = studentRepo.findByUserId(user.getId());
        if (profile.isPresent() && !registration.isRegistered(profile.get().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Complete annual registration to access academics");
        }
        return profile;
    }

    @GetMapping("/my-subjects")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getMySubjects(Authentication auth,
                                           @RequestParam(defaultValue = "false") boolean fullYear) {
        Optional<StudentProfile> opt = currentStudent(auth);
        if (opt.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        StudentProfile student = opt.get();
        if (fullYear) {
            var subjects = subjectRepo.findByCourseIdAndYearOfStudyOrderBySemesterAscCodeAscNameAsc(
                    student.getCourse().getId(), student.getCurrentYear());
            return ResponseEntity.ok(subjects.stream()
                    .map(subject -> new StudentSubjectView(subject.getId(), subject.getName(), subject.getCode(),
                            subject.getCredits(), subject.getYearOfStudy(), subject.getSemester()))
                    .toList());
        }
        return ResponseEntity.ok(subjectRepo.findForStudentCourse(
                student.getCourse().getId(),
                student.getCurrentYear(),
                student.getCurrentSemester()));
    }

    public record StudentSubjectView(Long id, String name, String code, int credits, int yearOfStudy, int semester) {}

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
                registration.academicYear(),
                student.getCurrentSemester()));
    }

    @GetMapping("/my-assessments")
    @PreAuthorize("hasRole('STUDENT')")
    public List<StudentAssessmentView> getMyAssessments(Authentication auth) {
        return currentStudent(auth).map(student -> {
            var shown = new java.util.HashSet<Long>();
            return assessmentResultRepo.findCourseworkForStudent(student.getId()).stream()
                    .filter(result -> shown.add(result.getAssessment().getId()))
                    .map(result -> {
                        var assessment = result.getAssessment();
                        var subject = assessment.getSubject();
                        var date = assessment.getDateGiven();
                        return new StudentAssessmentView(assessment.getId(), subject.getId(), subject.getName(),
                                subject.getCode(), subject.getCredits(), subject.getYearOfStudy(), subject.getSemester(),
                                date == null ? null : registration.academicYear(date),
                                assessment.getName(), assessment.getType(), date, result.getScoreObtained(),
                                assessment.getMaxScore(), assessment.getWeight());
                    }).toList();
        }).orElseGet(List::of);
    }

    public record StudentAssessmentView(Long id, Long subjectId, String subjectName, String subjectCode,
                                        int credits, int yearOfStudy, int semester, Integer academicYear,
                                        String name, String type, java.time.LocalDate date, double score,
                                        double maxScore, double weight) {}

    @GetMapping("/history")
    @PreAuthorize("hasRole('STUDENT')")
    public List<AcademicResultView> getMyHistory(Authentication auth) {
        return currentStudent(auth)
                .map(student -> academicService.assessmentGrades(student.getId()).stream()
                        .sorted(Comparator.comparingInt(SubjectResult::getAcademicYear)
                                .thenComparingInt(SubjectResult::getSemester).reversed())
                        .map(result -> new AcademicResultView(
                                result.getId().toString(),
                                result.getSubject().getId(),
                                result.getSubject().getYearOfStudy(),
                                result.getSubject().getName(),
                                result.getSubject().getCode(),
                                result.getFinalScore(),
                                result.getGrade(),
                                result.getGradePoint(),
                                result.getCredits(),
                                result.getAcademicYear(),
                                result.getSemester(), result.getProgressionStatus(),
                                result.getCourseworkPercent(), result.getExaminationPercent(), result.getSupplementaryPercent()))
                        .toList())
                .orElseGet(List::of);
    }

    public record AcademicResultView(
            String id, Long subjectId, int yearOfStudy, String subjectName, String subjectCode, double finalScore, String grade,
            double gradePoint, int credits, int academicYear, int semester, String progressionStatus,
            Double courseworkPercent, Double examinationPercent, Double supplementaryPercent) {}

    @GetMapping("/gpa")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getMyGpa(Authentication auth) {
        Optional<StudentProfile> opt = currentStudent(auth);
        if (opt.isEmpty()) {
            return ResponseEntity.ok(Map.of(
                    "semesterGpa", 0.0,
                    "cumulativeGpa", 0.0,
                    "semester", 1,
                    "year", registration.academicYear(),
                    "enrolled", false
            ));
        }
        StudentProfile student = opt.get();
        return ResponseEntity.ok(Map.of(
                "semesterGpa", academicService.calculateSemesterGpa(
                        student.getId(), registration.academicYear(), student.getCurrentSemester()),
                "cumulativeGpa", academicService.calculateCumulativeGpa(student.getId()),
                "semester", student.getCurrentSemester(),
                "year", student.getCurrentYear(),
                "academicYear", registration.academicYear(),
                "enrolled", true,
                "registrationNumber", student.getRegistrationNumber(),
                "programme", student.getCourse().getCourseName(),
                "progressionStatus", academicService.progressionStanding(student.getId(), registration.academicYear(), student.getCurrentSemester())
        ));
    }

    @GetMapping("/gpa/summary")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<?> getGpaSummary(Authentication auth,
                                          @RequestParam(required = false) Integer year,
                                          @RequestParam(required = false) Integer semester) {
        if (semester != null && (year == null || semester < 1 || semester > 2)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Select an academic year and semester"));
        }
        return currentStudent(auth)
                .<ResponseEntity<?>>map(student -> ResponseEntity.ok(academicService.summarizeGpa(student.getId(), year, semester)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/progression-policy")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public ResponseEntity<?> progressionPolicy() {
        return academicService.progressionPolicy().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/progression-policy")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public AcademicService.ProgressionPolicy updateProgressionPolicy(@RequestBody AcademicService.ProgressionPolicy policy) {
        return academicService.saveProgressionPolicy(policy);
    }

    @GetMapping("/subject-result/{subjectId}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public ResponseEntity<SubjectResult> subjectResult(@PathVariable Long subjectId, @RequestParam Long studentId,
                                                      @RequestParam int year, @RequestParam int semester) {
        return subjectResultRepo.findFirstByStudentIdAndSubjectIdAndAcademicYearAndSemesterOrderByIdDesc(
                studentId, subjectId, year, semester).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/subject-result/{subjectId}/supplementary")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    @org.springframework.transaction.annotation.Transactional
    public SubjectResult supplementary(@PathVariable Long subjectId, @RequestParam Long studentId,
                                       @RequestParam int year, @RequestParam int semester,
                                       @RequestBody SupplementaryMark mark) {
        studentRepo.findForGrading(studentId).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Student not found"));
        semesters.requireOpen(year, semester);
        var result = subjectResultRepo.findFirstByStudentIdAndSubjectIdAndAcademicYearAndSemesterOrderByIdDesc(
                studentId, subjectId, year, semester).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Finalize the original result first"));
        if (mark.percentage() == null) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Enter the supplementary score");
        return academicService.recordSupplementary(result, mark.percentage());
    }

    public record SupplementaryMark(Double percentage) {}

    @GetMapping("/grading-year")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public int gradingYear() { return registration.academicYear(); }

    @PostMapping("/calculate/{subjectId}")
    @org.springframework.transaction.annotation.Transactional
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public ResponseEntity<?> calculateResult(
            @PathVariable Long subjectId,
            @RequestParam Long studentId,
            @RequestParam int year,
            @RequestParam int semester) {
        StudentProfile student = studentRepo.findForGrading(studentId)
                .orElseThrow(() -> new RuntimeException("Student profile not found"));
        Subject subject = subjectRepo.lockForCurriculum(subjectId)
                .orElseThrow(() -> new RuntimeException("Subject not found"));
        if (!student.getCourse().getId().equals(subject.getCourse().getId()) || subject.getSemester() != semester) {
            return ResponseEntity.badRequest().body(Map.of("error", "Choose the student's programme subject and its semester"));
        }
        semesters.requireOpen(year, semester);
        return ResponseEntity.ok(academicService.calculateSubjectResult(student, subject, year, semester));
    }
}
