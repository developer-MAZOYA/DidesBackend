package org.dides.studentmanagement.service;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;
import java.util.List;

public interface AdmissionService {
    AdmissionResponse createAdmission(CreateAdmissionRequest request);
    AdmissionResponse updatePersonalInfo(Long admissionId, AdmissionPersonInfo info);
    AdmissionResponse updateNextOfKin(Long admissionId, AdmissionNextOfKin kin);
    AdmissionResponse updateEducationBackgrounds(Long admissionId, List<AdmissionEdu> education);
    AdmissionResponse updateSponsor(Long admissionId, AdmissionSponsor sponsor, boolean hasSponsor);
    AdmissionResponse updateCourseSelection(Long admissionId, CourseSelectionRequest request);
    AdmissionResponse submitAdmission(Long admissionId, boolean agreeTermsOfDides,
            java.util.Map<String, org.springframework.web.multipart.MultipartFile> documents);

    byte[] getDocument(Long admissionId, String type);

    NectaResultResponse retrieveNectaResults(
            Long admissionId,
            NectaResultRequest request
    );
    // ✅ NEW
    AdmissionResponse approveAdmission(Long admissionId, String approvedByEmail, String reason);
    org.dides.studentmanagement.events.AdmissionEmailEvent approvalEmail(Long admissionId);
    AdmissionResponse rejectAdmission(Long admissionId, String rejectedByEmail, String reason);
    AdmissionResponse confirmAdmission(Long admissionId, String confirmationCode, String password);

    AdmissionResponse getAdmissionById(Long admissionId);
    AdmissionResponse getAdmissionByEmail(String email);
    List<AdmissionResponse> getAllAdmissions();
    boolean validateAdmissionCompletion(Long admissionId);
}
