package org.dides.studentmanagement.service;

import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AcademicService {

    @Autowired private AssessmentResultRepo assessmentResultRepo;
    @Autowired private SubjectResultRepo subjectResultRepo;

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
        List<AssessmentResult> results = assessmentResultRepo
                .findByStudentIdAndAssessmentSubjectId(student.getId(), subject.getId());
        if (results.isEmpty()) return null;

        double finalScore = 0;
        for (AssessmentResult res : results) {
            Assessment a = res.getAssessment();
            finalScore += ((res.getScoreObtained() / a.getMaxScore()) * 100) * a.getWeight();
        }

        GradePoint gp = evaluateGrade(finalScore);

        SubjectResult sr = new SubjectResult();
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

    public double calculateSemesterGpa(Long studentId, int year, int semester) {
        List<SubjectResult> results = subjectResultRepo
                .findByStudentIdAndAcademicYearAndSemester(studentId, year, semester);
        if (results.isEmpty()) return 0.0;
        double totalGP = 0; int totalCredits = 0;
        for (SubjectResult sr : results) {
            totalGP += sr.getGradePoint() * sr.getCredits();
            totalCredits += sr.getCredits();
        }
        return totalCredits == 0 ? 0.0 : Math.round((totalGP / totalCredits) * 100.0) / 100.0;
    }

    public double calculateCumulativeGpa(Long studentId) {
        List<SubjectResult> results = subjectResultRepo.findByStudentId(studentId);
        if (results.isEmpty()) return 0.0;
        double totalGP = 0; int totalCredits = 0;
        for (SubjectResult sr : results) {
            totalGP += sr.getGradePoint() * sr.getCredits();
            totalCredits += sr.getCredits();
        }
        return totalCredits == 0 ? 0.0 : Math.round((totalGP / totalCredits) * 100.0) / 100.0;
    }
}
