package org.dides.studentmanagement.service;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.model.*;

import java.util.List;

public interface AdmissionService {
    AdmissionResponse createAdmission(CreateAdmissionRequest request);
    AdmissionResponse updatePersonalInfo(Long admissionId, AdmissionPersonInfo info);
    AdmissionResponse updateNextOfKin(Long admissionId, AdmissionNextOfKin kin);
    AdmissionResponse updateEducationBackgrounds(Long admissionId, List<AdmissionEdu> education);
    AdmissionResponse updateSponsor(Long admissionId, AdmissionSponsor sponsor, boolean hasSponsor);
    AdmissionResponse updateCourseSelection(Long admissionId, CourseSelectionRequest request);
    AdmissionResponse submitAdmission(Long admissionId, boolean agreeTermsOfDides);

    // ✅ NEW
    AdmissionResponse approveAdmission(Long admissionId, String approvedByEmail, String reason);
    AdmissionResponse rejectAdmission(Long admissionId, String rejectedByEmail, String reason);
    AdmissionResponse confirmAdmission(Long admissionId, String confirmationCode);

    AdmissionResponse getAdmissionById(Long admissionId);
    AdmissionResponse getAdmissionByEmail(String email);
    List<AdmissionResponse> getAllAdmissions();
    boolean validateAdmissionCompletion(Long admissionId);
}
