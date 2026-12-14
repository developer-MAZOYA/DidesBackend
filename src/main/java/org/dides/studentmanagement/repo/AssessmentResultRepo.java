package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AssessmentResultRepo extends JpaRepository<AssessmentResult, Long> {
    boolean existsByAssessmentId(Long assessmentId);
    boolean existsByAssessmentSubjectId(Long subjectId);
    List<AssessmentResult> findByStudentIdAndAssessmentSubjectId(Long studentId, Long subjectId);
    Optional<AssessmentResult> findFirstByStudentIdAndAssessmentIdOrderByIdDesc(Long studentId, Long assessmentId);
    List<AssessmentResult> findByAssessmentId(Long assessmentId);
}
