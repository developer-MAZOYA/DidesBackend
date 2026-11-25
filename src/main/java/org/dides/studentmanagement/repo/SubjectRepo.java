package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SubjectRepo extends JpaRepository<Subject, Long> {
    List<Subject> findByCourseCourseId(Long courseId);
    List<Subject> findByCourseCourseIdAndYearOfStudyAndSemester(Long courseId, int year, int semester);
}
