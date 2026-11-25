package org.dides.studentmanagement.service.Impl;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.enums.AdmissionStatus;
import org.dides.studentmanagement.enums.Roles;
import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.dides.studentmanagement.service.AdmissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class AdmissionServiceImpl implements AdmissionService {

    @Autowired private AdmissionRepository admissionRepository;
    @Autowired private CoursesRepo coursesRepository;
    @Autowired private AdmissionSelectedCourseRepository selectedCourseRepository;
    @Autowired private UserRepo userRepo;                    // ✅ NEW
    @Autowired private StudentProfileRepo studentProfileRepo; // ✅ NEW
    @Autowired private BCryptPasswordEncoder passwordEncoder; // ✅ NEW

    // ---------------- mapper ----------------

    private AdmissionResponse convertToResponse(Admission a) {
        AdmissionResponse r = new AdmissionResponse(
                a.getAdmissionId(),
                a.getApplicationNumber(),
                a.getPersonalInfo(),
                a.getNextOfKin(),
                a.getEducationBackgrounds(),
                a.getSponsor(),
                a.getSelectedCourses(),
                a.getStatus().name(),
                a.getCurrentStep(),
                a.getCreatedAt(),
                a.getSubmittedAt(),
                "Admission processed successfully");

        r.setDecisionAt(a.getDecisionAt());
        r.setDecisionBy(a.getDecisionBy());
        r.setDecisionReason(a.getDecisionReason());
        r.setConfirmedAt(a.getConfirmedAt());
        r.setConfirmationCode(
                a.getStatus() == AdmissionStatus.APPROVED
                        || a.getStatus() == AdmissionStatus.CONFIRMED
                        ? a.getConfirmationCode() : null);

        return r;
    }

    // ---------------- create ----------------

    @Override
    public AdmissionResponse createAdmission(CreateAdmissionRequest request) {
        if (request.getEmail() != null) {
            admissionRepository.findByPersonalInfoEmail(request.getEmail())
                    .ifPresent(a -> {
                        throw new RuntimeException("Admission already exists for email: "
                                + request.getEmail());
                    });
        }

        Admission admission = new Admission();
        AdmissionPersonInfo personalInfo = new AdmissionPersonInfo();
        personalInfo.setEmail(request.getEmail());
        personalInfo.setFirstname(request.getFirstname());
        personalInfo.setLastname(request.getLastname());
        admission.setPersonalInfo(personalInfo);
        admission.setCurrentStep("personal_info");

        return convertToResponse(admissionRepository.save(admission));
    }

    // ---------------- wizard steps ----------------

    @Override
    public AdmissionResponse updatePersonalInfo(Long admissionId, AdmissionPersonInfo personalInfo) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));
        admission.setPersonalInfo(personalInfo);
        admission.setCurrentStep("next_of_kin");
        Admission updated = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(updated);
        response.setMessage("Personal information updated successfully");
        return response;
    }

    @Override
    public AdmissionResponse updateNextOfKin(Long admissionId, AdmissionNextOfKin nextOfKin) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));
        admission.setNextOfKin(nextOfKin);
        admission.setCurrentStep("education");
        Admission updated = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(updated);
        response.setMessage("Next of kin information updated successfully");
        return response;
    }

    @Override
    public AdmissionResponse updateEducationBackgrounds(Long admissionId, List<AdmissionEdu> educationBackgrounds) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));
        admission.getEducationBackgrounds().clear();
        educationBackgrounds.forEach(edu -> edu.setAdmission(admission));
        admission.getEducationBackgrounds().addAll(educationBackgrounds);
        admission.setCurrentStep("sponsor");
        Admission updated = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(updated);
        response.setMessage("Education background updated successfully");
        return response;
    }

    @Override
    public AdmissionResponse updateSponsor(Long admissionId, AdmissionSponsor sponsor, boolean hasSponsor) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        admission.setHasSponsor(hasSponsor);
        if (hasSponsor) {
            if (sponsor == null) {
                throw new RuntimeException("Sponsor details are required when 'Yes' is selected");
            }
            sponsor.setInstitutionName(
                    "Dodoma Institute of Development and Entrepreneurship Studies-DIDES");
            admission.setSponsor(sponsor);
        } else {
            admission.setSponsor(null);
        }
        admission.setCurrentStep("course_selection");
        Admission updated = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(updated);
        response.setMessage("Sponsor information updated successfully");
        return response;
    }

    @Override
    public AdmissionResponse updateCourseSelection(Long admissionId, CourseSelectionRequest request) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));
        applyCourseSelection(admission, request.getSelectedCourseIds());
        admission.setCurrentStep("review");
        Admission updated = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(updated);
        response.setMessage("Course selection updated successfully");
        return response;
    }

    // ---------------- submit / decision / confirm ----------------

    @Override
    public AdmissionResponse submitAdmission(Long admissionId, boolean agreeTermsOfDides) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        if (!agreeTermsOfDides) {
            throw new RuntimeException("You must accept the terms before submitting");
        }
        if (!validateAdmissionCompletion(admissionId)) {
            throw new RuntimeException("Cannot submit incomplete admission. Please complete all steps.");
        }

        admission.setAgreeTermsOfDides(true);
        admission.setStatus(AdmissionStatus.SUBMITTED);
        admission.setSubmittedAt(LocalDateTime.now());

        Admission saved = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(saved);
        response.setMessage("Admission submitted successfully! Your application number is: "
                + saved.getApplicationNumber());
        return response;
    }

    @Override
    public AdmissionResponse approveAdmission(Long admissionId, String approvedByEmail, String reason) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        if (admission.getStatus() != AdmissionStatus.SUBMITTED) {
            throw new RuntimeException("Only SUBMITTED admissions can be approved. Current: "
                    + admission.getStatus());
        }

        admission.setStatus(AdmissionStatus.APPROVED);
        admission.setDecisionAt(LocalDateTime.now());
        admission.setDecisionBy(approvedByEmail);
        admission.setDecisionReason(reason);
        admission.setConfirmationCode(generateConfirmationCode());

        Admission saved = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(saved);
        response.setMessage("Admission approved. Confirmation code: "
                + saved.getConfirmationCode());
        return response;
    }

    @Override
    public AdmissionResponse rejectAdmission(Long admissionId, String rejectedByEmail, String reason) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        if (admission.getStatus() != AdmissionStatus.SUBMITTED) {
            throw new RuntimeException("Only SUBMITTED admissions can be rejected. Current: "
                    + admission.getStatus());
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new RuntimeException("A rejection reason is required");
        }

        admission.setStatus(AdmissionStatus.REJECTED);
        admission.setDecisionAt(LocalDateTime.now());
        admission.setDecisionBy(rejectedByEmail);
        admission.setDecisionReason(reason.trim());
        admission.setConfirmationCode(null);

        Admission saved = admissionRepository.save(admission);
        AdmissionResponse response = convertToResponse(saved);
        response.setMessage("Admission rejected. Applicant will see the reason.");
        return response;
    }

    // ---------------- CONFIRM (with auto-enrollment) ----------------

    @Override
    public AdmissionResponse confirmAdmission(Long admissionId, String confirmationCode) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        if (admission.getStatus() != AdmissionStatus.APPROVED) {
            throw new RuntimeException("Only APPROVED admissions can be confirmed. Current: "
                    + admission.getStatus());
        }
        if (confirmationCode == null
                || !confirmationCode.equalsIgnoreCase(admission.getConfirmationCode())) {
            throw new RuntimeException("Invalid confirmation code");
        }

        admission.setStatus(AdmissionStatus.CONFIRMED);
        admission.setConfirmedAt(LocalDateTime.now());
        Admission saved = admissionRepository.save(admission);

        // ✅ Auto-create the user account and student profile upon confirmation
        try {
            enrollStudentFromAdmission(saved);
        } catch (Exception e) {
            // Log but don't fail the confirmation — account may already exist
            System.err.println("Auto-enrollment failed: " + e.getMessage());
        }

        AdmissionResponse response = convertToResponse(saved);
        response.setMessage("Admission confirmed. Welcome to DIDES! You can now log in.");
        return response;
    }

    /** Creates a User account (if missing) and a StudentProfile for the confirmed applicant. */
    private void enrollStudentFromAdmission(Admission admission) {
        String email = admission.getPersonalInfo().getEmail();

        // 1. Check if user exists; create if not
        Users user = userRepo.findByEmail(email);
        if (user == null) {
            user = new Users();
            user.setFirstname(admission.getPersonalInfo().getFirstname());
            user.setLastname(admission.getPersonalInfo().getLastname());
            user.setEmail(email);
            // Default password — student must change it on first login
            user.setPassword(passwordEncoder.encode("ChangeMe!2026"));
            user.setRole(Roles.STUDENT);
            user = userRepo.save(user);
        }

        // 2. Check if StudentProfile exists; create if not
        if (studentProfileRepo.findByUserId(user.getId()).isEmpty()) {
            // Use the first selected course as their program
            if (admission.getSelectedCourses() == null || admission.getSelectedCourses().isEmpty()) {
                throw new RuntimeException("No courses selected for this admission");
            }

            AdmissionCourses assignedCourse = admission.getSelectedCourses().get(0).getCourse();

            StudentProfile profile = new StudentProfile();
            profile.setUser(user);
            profile.setCourse(assignedCourse);
            profile.setRegistrationNumber(generateRegistrationNumber(user.getId()));
            profile.setCurrentYear(1);
            profile.setCurrentSemester(1);
            profile.setEnrolledAt(LocalDate.now());
            studentProfileRepo.save(profile);
        }
    }

    /** Generates a unique registration number like T2026-00042 */
    private String generateRegistrationNumber(Long userId) {
        int year = LocalDate.now().getYear();
        return "T" + year + "-" + String.format("%05d", userId);
    }

    // ---------------- reads ----------------

    @Override
    public AdmissionResponse getAdmissionById(Long admissionId) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));
        return convertToResponse(admission);
    }

    @Override
    public AdmissionResponse getAdmissionByEmail(String email) {
        Admission admission = admissionRepository.findByPersonalInfoEmail(email)
                .orElseThrow(() -> new RuntimeException("Admission not found with email: " + email));
        return convertToResponse(admission);
    }

    @Override
    public List<AdmissionResponse> getAllAdmissions() {
        return admissionRepository.findAll()
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public boolean validateAdmissionCompletion(Long admissionId) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new RuntimeException("Admission not found with id: " + admissionId));

        boolean sponsorOk = admission.isHasSponsor()
                ? admission.getSponsor() != null
                : true;

        return admission.getPersonalInfo() != null
                && admission.getNextOfKin() != null
                && !admission.getEducationBackgrounds().isEmpty()
                && sponsorOk
                && !admission.getSelectedCourses().isEmpty();
    }

    // ---------------- internal helpers ----------------

    private void applyCourseSelection(Admission admission, List<Long> selectedCourseIds) {
        selectedCourseRepository.deleteByAdmission(admission);
        admission.getSelectedCourses().clear();

        List<AdmissionCourses> courses = coursesRepository.findAllById(selectedCourseIds);
        if (courses.size() != selectedCourseIds.size()) {
            throw new RuntimeException("One or more selected courses were not found");
        }
        if (courses.stream().anyMatch(c -> !c.getActive())) {
            throw new RuntimeException("Cannot select inactive courses");
        }

        List<AdmissionSelectedCourse> selected = new ArrayList<>();
        for (int i = 0; i < courses.size(); i++) {
            AdmissionSelectedCourse sc = new AdmissionSelectedCourse();
            sc.setAdmission(admission);
            sc.setCourse(courses.get(i));
            sc.setPriorityOrder(i + 1);
            selected.add(sc);
        }
        admission.getSelectedCourses().addAll(selected);
    }

    private String generateConfirmationCode() {
        return "DIDES-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
