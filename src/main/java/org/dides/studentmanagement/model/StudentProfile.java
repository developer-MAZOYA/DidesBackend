package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity
@Table(name = "student_profiles")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class StudentProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private Users user;

    @ManyToOne
    @JoinColumn(name = "course_id", nullable = false)
    private AdmissionCourses course;

    @Column(unique = true, nullable = false)
    private String registrationNumber;
    private int currentYear;
    private int currentSemester;
    private LocalDate enrolledAt;
}
