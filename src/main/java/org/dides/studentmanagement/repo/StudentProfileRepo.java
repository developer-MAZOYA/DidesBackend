package org.dides.studentmanagement.repo;

import org.dides.studentmanagement.model.StudentProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface StudentProfileRepo extends JpaRepository<StudentProfile, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from StudentProfile profile where profile.id = :id")
    Optional<StudentProfile> findForGrading(@Param("id") Long id);

    Optional<StudentProfile> findByUserId(Long userId);

    Optional<StudentProfile> findByRegistrationNumber(String regNo);

}
