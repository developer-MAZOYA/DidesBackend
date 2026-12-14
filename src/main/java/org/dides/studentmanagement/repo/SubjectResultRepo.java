package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.SubjectResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface SubjectResultRepo extends JpaRepository<SubjectResult, Long> {
    boolean existsBySubjectId(Long subjectId);
    List<SubjectResult> findByStudentIdAndAcademicYearAndSemester(Long studentId, int year, int semester);
    List<SubjectResult> findByStudentId(Long studentId);
    Optional<SubjectResult> findFirstByStudentIdAndSubjectIdAndAcademicYearAndSemesterOrderByIdDesc(
            Long studentId, Long subjectId, int academicYear, int semester);
}
