package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.Admission;
import org.dides.studentmanagement.model.AdmissionSelectedCourse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AdmissionSelectedCourseRepository extends JpaRepository<AdmissionSelectedCourse, Long> {

    List<AdmissionSelectedCourse> findByAdmission(Admission admission);
    @Query("SELECT a FROM AdmissionSelectedCourse a WHERE a.course.id = :courseId")

    List<AdmissionSelectedCourse> findByCourseId(@Param("courseId") Long courseId);
    void deleteByAdmission(Admission admission);

}
