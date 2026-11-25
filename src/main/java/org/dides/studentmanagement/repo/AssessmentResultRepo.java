package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AssessmentResultRepo extends JpaRepository<AssessmentResult, Long> {
    List<AssessmentResult> findByStudentIdAndAssessmentSubjectId(Long studentId, Long subjectId);
    List<AssessmentResult> findByAssessmentId(Long assessmentId);
}
