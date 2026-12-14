package org.dides.studentmanagement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;


@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "courses")
public class AdmissionCourses {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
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

        private String courseName;

    @Column(name = "head_of_department", length = 180)
    private String headOfDepartment;

        // COURSE TYPES: CERTIFICATE, DIPLOMA, VETA, SHORT
        private String courseType;

        // Applies only for VETA courses (Long / Short)
        private String natureOfCourse;


        private Boolean isFree = false;


        private Boolean active = true;

    @JsonIgnore
    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Subject> subjects;
}
