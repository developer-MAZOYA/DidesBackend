package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.SubjectResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SubjectResultRepo extends JpaRepository<SubjectResult, Long> {
    List<SubjectResult> findByStudentIdAndAcademicYearAndSemester(Long studentId, int year, int semester);
    List<SubjectResult> findByStudentId(Long studentId);
}
