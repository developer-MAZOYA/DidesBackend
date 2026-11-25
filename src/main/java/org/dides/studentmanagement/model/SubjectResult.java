package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "subject_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class SubjectResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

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
}
