package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "student_profiles")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class StudentProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(
            name = "uuid",
            nullable = false,
            unique = true,
            updatable = false,
            length = 36
    )
    private String uuid;

    @PrePersist
    protected void onCreate() {
        if (uuid == null || uuid.isBlank()) {
            uuid = UUID.randomUUID().toString();
        }
    }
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
