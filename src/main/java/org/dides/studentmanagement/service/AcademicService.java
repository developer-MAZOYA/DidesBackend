package org.dides.studentmanagement.service;

import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Comparator;

@Service
public class AcademicService {

    @Autowired private AssessmentResultRepo assessmentResultRepo;
    @Autowired private AssessmentRepo assessments;
    @Autowired private SubjectResultRepo subjectResultRepo;
    @Autowired private StudentProfileRepo studentProfileRepo;
    @Autowired private AnnualRegistrationService registration;

    @Autowired private org.springframework.jdbc.core.JdbcTemplate db;

    public record ProgressionPolicy(double courseworkMin, double examMin, double supplementaryMin, double gpaMin, String scope) {}

    public java.util.Optional<ProgressionPolicy> progressionPolicy() {
        return db.query("""
                SELECT coursework_min, exam_min, supplementary_min, gpa_min, gpa_scope
                FROM academic_progression_policy WHERE id = 1
                """, (rs, row) -> new ProgressionPolicy(rs.getDouble(1), rs.getDouble(2), rs.getDouble(3),
                rs.getDouble(4), rs.getString(5))).stream().findFirst();
    }

    public ProgressionPolicy saveProgressionPolicy(ProgressionPolicy policy) {
        if (!validPercentage(policy.courseworkMin()) || !validPercentage(policy.examMin())
                || !validPercentage(policy.supplementaryMin()) || !Double.isFinite(policy.gpaMin())
                || policy.gpaMin() < 0 || policy.gpaMin() > 5
                || policy.scope() == null || !Set.of("SEMESTER", "ACADEMIC_YEAR", "CUMULATIVE").contains(policy.scope())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Enter valid percentages, a GPA between 0 and 5, and a GPA period");
        }
        db.update("""
                INSERT INTO academic_progression_policy (id, coursework_min, exam_min, supplementary_min, gpa_min, gpa_scope)
                VALUES (1, ?, ?, ?, ?, ?) ON CONFLICT (id) DO UPDATE SET
                coursework_min = excluded.coursework_min, exam_min = excluded.exam_min,
                supplementary_min = excluded.supplementary_min, gpa_min = excluded.gpa_min, gpa_scope = excluded.gpa_scope
                """, policy.courseworkMin(), policy.examMin(), policy.supplementaryMin(), policy.gpaMin(), policy.scope());
        return policy;
    }

    private GradePoint evaluateGrade(double score) {
        if (score >= 80) return new GradePoint("A", 5.0);
        if (score >= 70) return new GradePoint("B+", 4.0);
        if (score >= 60) return new GradePoint("B", 3.0);
        if (score >= 50) return new GradePoint("C", 2.0);
        if (score >= 40) return new GradePoint("D", 1.0);
        return new GradePoint("F", 0.0);
    }
    private record GradePoint(String grade, double point) {}

    @Transactional
    public SubjectResult calculateSubjectResult(StudentProfile student, Subject subject, int academicYear, int semester) {
        studentProfileRepo.findForGrading(student.getId()).orElseThrow();
        Set<Long> assessmentsCounted = new HashSet<>();
        List<AssessmentResult> results = assessmentResultRepo
                .findByStudentIdAndAssessmentSubjectId(student.getId(), subject.getId()).stream()
                .filter(result -> result.getAssessment().getDateGiven() == null
                        || registration.academicYear(result.getAssessment().getDateGiven()) == academicYear)
                .filter(result -> result.getAssessment().getMaxScore() > 0)
                .sorted(Comparator.comparing(AssessmentResult::getId).reversed())
                .filter(result -> assessmentsCounted.add(result.getAssessment().getId()))
                .toList();
        if (results.isEmpty()) return null;

        double finalScore = 0;
        double courseworkPoints = 0, courseworkWeight = 0;
        double examinationPoints = 0, examinationWeight = 0;
        for (AssessmentResult res : results) {
            Assessment a = res.getAssessment();
            double points = res.getScoreObtained() / a.getMaxScore() * 100 * a.getWeight();
            finalScore += points;
            if ("EXAM".equalsIgnoreCase(a.getType())) {
                examinationPoints += points;
                examinationWeight += a.getWeight();
            } else {
                courseworkPoints += points;
                courseworkWeight += a.getWeight();
            }
        }

        GradePoint gp = evaluateGrade(finalScore);

        SubjectResult sr = subjectResultRepo.findFirstByStudentIdAndSubjectIdAndAcademicYearAndSemesterOrderByIdDesc(
                student.getId(), subject.getId(), academicYear, semester).orElseGet(SubjectResult::new);
        if (sr.getSupplementaryPercent() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "A supplementary attempt is already recorded for this result");
        }
        sr.setCourseworkPercent(courseworkWeight > 0 ? courseworkPoints / courseworkWeight : null);
        sr.setExaminationPercent(examinationWeight > 0 ? examinationPoints / examinationWeight : null);
        double expectedWeight = assessments.findBySubjectId(subject.getId()).stream()
                .filter(a -> a.getDateGiven() == null || registration.academicYear(a.getDateGiven()) == academicYear)
                .mapToDouble(a -> assessmentsCounted.contains(a.getId()) ? 0 : a.getWeight())
                .sum();
        sr.setProgressionStatus(expectedWeight > 0.000001 ? "REVIEW_REQUIRED"
                : initialOutcome(sr.getCourseworkPercent(), sr.getExaminationPercent()));
        sr.setStudent(student);
        sr.setSubject(subject);
        sr.setFinalScore(Math.round(finalScore * 10.0) / 10.0);
        sr.setGrade(gp.grade());
        sr.setGradePoint(gp.point());
        sr.setCredits(subject.getCredits());
        sr.setAcademicYear(academicYear);
        sr.setSemester(semester);
        return subjectResultRepo.save(sr);
    }

    private String initialOutcome(Double coursework, Double exam) {
        return progressionPolicy().map(policy -> {
            if (coursework == null || exam == null) return "REVIEW_REQUIRED";
            if (exam < policy.examMin()) return "SUPPLEMENTARY_REQUIRED";
            return coursework < policy.courseworkMin() ? "CARRY_OVER" : "PASSED";
        }).orElse("RULES_REQUIRED");
    }

    private boolean validPercentage(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 100;
    }

    @Transactional
    public SubjectResult recordSupplementary(SubjectResult result, double percentage) {
        if (!validPercentage(percentage)) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Enter a supplementary percentage between 0 and 100");
        }
        var policy = progressionPolicy().orElse(null);
        if (policy == null || !"SUPPLEMENTARY_REQUIRED".equals(result.getProgressionStatus())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "This result does not have a supplementary attempt open under the configured rules");
        }
        result.setSupplementaryPercent(percentage);
        result.setProgressionStatus(percentage < policy.supplementaryMin() ? "CARRY_OVER" : "SUPPLEMENTARY_PASSED");
        return subjectResultRepo.save(result);
    }

    public String progressionStanding(Long student, int year, int semester) {
        var policy = progressionPolicy().orElse(null);
        if (policy == null) return "RULES_REQUIRED";
        var summary = switch (policy.scope()) {
            case "SEMESTER" -> summarizeGpa(student, year, semester);
            case "ACADEMIC_YEAR" -> summarizeGpa(student, year, null);
            case "CUMULATIVE" -> summarizeGpa(student, null, null);
            default -> null;
        };
        if (summary == null) return "RULES_REQUIRED";
        if (summary.gpa() == null) return "AWAITING_GRADES";
        return summary.gpa() < policy.gpaMin() ? "DISCO" : "GPA_REQUIREMENT_MET";
    }

    public record GpaSummary(int subjects, int credits, double qualityPoints, Double gpa) {}

    public GpaSummary summarizeGpa(Long studentId, Integer year, Integer semester) {
        var latest = assessmentGrades(studentId);
        int credits = 0;
        double points = 0.0;
        int subjects = 0;
        for (SubjectResult result : latest) {
            if ((year != null && result.getAcademicYear() != year)
                    || (semester != null && result.getSemester() != semester)
                    || result.getCredits() <= 0) continue;
            credits += result.getCredits();
            points += result.getGradePoint() * result.getCredits();
            subjects++;
        }
        return new GpaSummary(subjects, credits, points, credits == 0 ? null : Math.round(points / credits * 100.0) / 100.0);
    }

    public List<SubjectResult> assessmentGrades(Long studentId) {
        record ResultKey(Long subjectId, int year, int semester) {}
        var keys = new HashSet<ResultKey>();
        return subjectResultRepo.findByStudentId(studentId).stream()
                .sorted(Comparator.comparing(SubjectResult::getId).reversed())
                .filter(result -> keys.add(new ResultKey(result.getSubject().getId(), result.getAcademicYear(), result.getSemester())))
                .toList();
    }

    public double calculateSemesterGpa(Long studentId, int year, int semester) {
        return java.util.Objects.requireNonNullElse(summarizeGpa(studentId, year, semester).gpa(), 0.0);
    }

    public double calculateCumulativeGpa(Long studentId) {
        return java.util.Objects.requireNonNullElse(summarizeGpa(studentId, null, null).gpa(), 0.0);
    }
}
