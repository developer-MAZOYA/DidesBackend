package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AssessmentRepo extends JpaRepository<Assessment, Long> {
    List<Assessment> findBySubjectId(Long subjectId);
}
