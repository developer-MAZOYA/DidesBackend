
package org.dides.studentmanagement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.dides.studentmanagement.enums.QualificationType;
import org.dides.studentmanagement.enums.ExaminationType;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "education_background")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class AdmissionEdu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String uuid;

    // ==========================================
    // EXISTING EDUCATION INFORMATION
    // ==========================================

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private QualificationType qualificationType;

    @Column(name = "from_year")
    private Integer fromYear;

    @Column(name = "to_year")
    private Integer toYear;

    private String schoolName;

    private String country;

    private String division;

    private String indexNumber;

    // ==========================================
    // NECTA EXAMINATION INFORMATION
    // ==========================================

    @Enumerated(EnumType.STRING)
    private ExaminationType examinationType;

    private Integer examinationYear;

    private String points;

    private String averageGrade;

    @Column(length = 50)
    private String resultSource;

    @Column(length = 1000)
    private String resultSourceUrl;

    @Column(length = 50)
    private String verificationStatus = "PENDING";

    private boolean nectaResultFound = false;

    private boolean nectaVerified = false;

    private LocalDateTime resultsRetrievedAt;

    @Column(columnDefinition = "TEXT")
    private String subjectResults;

    // ==========================================
    // ADMISSION RELATIONSHIP
    // ==========================================

    @ManyToOne
    @JoinColumn(name = "admission_id")
    @JsonIgnore
    private Admission admission;

    // ==========================================
    // ENTITY LIFECYCLE
    // ==========================================

    @PrePersist
    protected void onCreate() {

        if (uuid == null || uuid.isBlank()) {
            uuid = UUID.randomUUID().toString();
        }

        if (verificationStatus == null) {
            verificationStatus = "PENDING";
        }
    }
}
