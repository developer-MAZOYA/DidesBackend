package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;
import org.dides.studentmanagement.enums.AdmissionStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "admissions")
public class Admission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long admissionId;

    @Column(unique = true, nullable = false)
    private String applicationNumber;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "personal_info_id")
    private AdmissionPersonInfo personalInfo;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "next_of_kin_id")
    private AdmissionNextOfKin nextOfKin;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "admission")
    private List<AdmissionEdu> educationBackgrounds = new ArrayList<>();

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "sponsor_id")
    private AdmissionSponsor sponsor;

    @Column(nullable = false)
    private boolean hasSponsor = false;

    @Column(nullable = false)
    private boolean agreeTermsOfDides = false;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "admission")
    private List<AdmissionSelectedCourse> selectedCourses = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    private AdmissionStatus status = AdmissionStatus.DRAFT;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime submittedAt;

    // ✅ NEW: decision metadata
    private LocalDateTime decisionAt;

    private String decisionBy;        // email of the staff member who approved/rejected

    @Column(length = 1000)
    private String decisionReason;    // feedback to applicant (required on REJECTED)

    // ✅ NEW: applicant confirmation
    private LocalDateTime confirmedAt;

    @Column(unique = true)
    private String confirmationCode;  // shown to applicant on approval; needed to confirm

    private String currentStep = "personal_info";

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (applicationNumber == null) {
            applicationNumber = "APP-" + LocalDateTime.now().getYear() + "-" +
                    String.format("%03d", (int)(Math.random() * 1000));
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
