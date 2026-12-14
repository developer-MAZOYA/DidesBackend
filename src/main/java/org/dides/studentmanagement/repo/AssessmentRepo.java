package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AssessmentRepo extends JpaRepository<Assessment, Long> {
    @org.springframework.data.jpa.repository.Query("select a.subject.id from Assessment a where a.id = :id")
    java.util.Optional<Long> findSubjectId(@org.springframework.data.repository.query.Param("id") Long id);

    List<Assessment> findBySubjectId(Long subjectId);
}
