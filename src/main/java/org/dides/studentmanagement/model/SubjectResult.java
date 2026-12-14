package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "subject_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class SubjectResult {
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
    @OneToOne(mappedBy = "subjectResult")
    @ManyToOne
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile student;

    @ManyToOne
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    private double finalScore;
    private String grade;
    private double gradePoint;
    private int credits;
    private int academicYear;
    private int semester;
    private Double courseworkPercent;
    private Double examinationPercent;
    private Double supplementaryPercent;
    private String progressionStatus;
}
