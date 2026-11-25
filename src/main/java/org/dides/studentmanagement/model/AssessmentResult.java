package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "assessment_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class AssessmentResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile student;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    private double scoreObtained;
}
