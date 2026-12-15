package org.dides.studentmanagement.dto;

import lombok.*;
import org.dides.studentmanagement.model.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class AdmissionResponse {
    private Long admissionId;
    private String applicationNumber;
    private AdmissionPersonInfo personalInfo;
    private AdmissionNextOfKin nextOfKin;
    private List<AdmissionEdu> educationBackgrounds;
    private AdmissionSponsor sponsor;
    private List<AdmissionSelectedCourse> selectedCourses;
    private String status;
    private String currentStep;
    private LocalDateTime createdAt;
    private LocalDateTime submittedAt;
    private LocalDateTime decisionAt;
    private String decisionBy;
    private String decisionReason;
    private LocalDateTime confirmedAt;
    private String confirmationCode;
    private String applicationAccessToken;
    private Boolean approvalEmailSent;
    private Boolean approvalSmsSent;
    private String registrationNumber;
    private boolean hasSponsor;
    private boolean agreeTermsOfDides;
    private String message;
    private List<String> attachmentTypes;

    // existing convenience constructor used in AdmissionServiceImpl
    public AdmissionResponse(Long admissionId, String applicationNumber,
                             AdmissionPersonInfo personalInfo, AdmissionNextOfKin nextOfKin,
                             List<AdmissionEdu> educationBackgrounds, AdmissionSponsor sponsor,
                             List<AdmissionSelectedCourse> selectedCourses,
                             String status, String currentStep,
                             LocalDateTime createdAt, LocalDateTime submittedAt,
                             String message) {
        this.admissionId = admissionId;
        this.applicationNumber = applicationNumber;
        this.personalInfo = personalInfo;
        this.nextOfKin = nextOfKin;
        this.educationBackgrounds = educationBackgrounds;
        this.sponsor = sponsor;
        this.selectedCourses = selectedCourses;
        this.status = status;
        this.currentStep = currentStep;
        this.createdAt = createdAt;
        this.submittedAt = submittedAt;
        this.message = message;
    }
}
