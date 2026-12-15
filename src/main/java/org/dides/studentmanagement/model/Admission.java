package org.dides.studentmanagement.model;

import jakarta.persistence.*;
import lombok.*;
import org.dides.studentmanagement.enums.AdmissionStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "admissions")
public class Admission {

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ElementCollection
    @CollectionTable(name = "admission_documents", joinColumns = @JoinColumn(name = "admission_id"))
    @MapKeyColumn(name = "document_type")
    @Column(name = "content", nullable = false, columnDefinition = "bytea")
    private java.util.Map<String, byte[]> documents = new java.util.HashMap<>();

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


    @Column(unique = true, nullable = false)
    private String applicationNumber;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "personal_info_id")
    private AdmissionPersonInfo personalInfo;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "next_of_kin_id")
    private AdmissionNextOfKin nextOfKin;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "admission", orphanRemoval = true)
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

    private LocalDateTime decisionAt;

    private String decisionBy;

    @Column(length = 1000)
    private String decisionReason;

    private LocalDateTime confirmedAt;

    private String confirmationCode;

    private int confirmationFailures;

    private LocalDateTime confirmationRetryAt;

    private String currentStep = "personal_info";

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (applicationNumber == null) {
            applicationNumber = "APP-" + LocalDateTime.now().getYear() + "-" +
                    String.format("%03d", (int)(Math.random() * 1000));
        }
        if (uuid == null || uuid.isBlank()) {
            uuid = UUID.randomUUID().toString();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
