package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.List;

@Entity
@Table(name = "subjects")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class Subject {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;
    private String code;
    private int credits;
    private int yearOfStudy;
    private int semester;

    @ManyToOne
    @JoinColumn(name = "course_id", nullable = false)
    private AdmissionCourses course;

    @OneToMany(mappedBy = "subject", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Assessment> assessments;
}
