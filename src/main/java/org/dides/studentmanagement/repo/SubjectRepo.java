package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SubjectRepo extends JpaRepository<Subject, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Subject s WHERE s.id = :id")
    java.util.Optional<Subject> lockForCurriculum(@Param("id") Long id);

    @Query("SELECT s FROM Subject s WHERE s.course.id = :courseId")
    List<Subject> findByCourseId(@Param("courseId") Long courseId);

    List<Subject> findByCourseIdAndYearOfStudyOrderBySemesterAscCodeAscNameAsc(Long courseId, int yearOfStudy);

    @Query("SELECT s FROM Subject s " +
            "WHERE s.course.id = :courseId " +
            "AND s.yearOfStudy = :year " +
            "AND s.semester = :semester")
    List<Subject> findForStudentCourse(@Param("courseId") Long courseId,
                                       @Param("year") int year,
                                       @Param("semester") int semester);
}
