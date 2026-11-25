package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.StudentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface StudentProfileRepo extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUserId(Long userId);
    List<StudentProfile> findByCourseCourseId(Long courseId);
   
    Optional<StudentProfile> findByRegistrationNumber(String regNo);

}
