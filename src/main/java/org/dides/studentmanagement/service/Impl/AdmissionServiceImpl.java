
package org.dides.studentmanagement.service.Impl;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.enums.AdmissionStatus;
import org.dides.studentmanagement.enums.Roles;
import org.dides.studentmanagement.events.AdmissionEmailEvent;
import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.repo.*;
import org.dides.studentmanagement.service.AdmissionService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.security.SecureRandom;
import java.util.Locale;
import org.dides.studentmanagement.service.ConfirmationAttemptException;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;

import org.dides.studentmanagement.service.NectaService;
import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;
import org.dides.studentmanagement.enums.QualificationType;


@Service
@Transactional
public class AdmissionServiceImpl implements AdmissionService {

    private static final SecureRandom CONFIRMATION_RANDOM = new SecureRandom();

    @Autowired
    private AdmissionRepository admissionRepository;

    @Autowired
    private CoursesRepo coursesRepository;

    @Autowired
    private AdmissionSelectedCourseRepository selectedCourseRepository;

    @Autowired
    private UserRepo userRepo;

    @Autowired
    private StudentProfileRepo studentProfileRepo;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private NectaService nectaService;

    @Autowired
    private ObjectMapper objectMapper;

    // ==========================================
    // RESPONSE MAPPER
    // ==========================================

    private AdmissionResponse convertToResponse(Admission a) {

        AdmissionResponse response = new AdmissionResponse(
                a.getId(),
                a.getApplicationNumber(),
                a.getPersonalInfo(),
                a.getNextOfKin(),
                a.getEducationBackgrounds(),
                a.getSponsor(),
                a.getSelectedCourses(),
                a.getStatus().name(),
                a.getStatus() == AdmissionStatus.DRAFT ? nextDraftStep(a) : "review",
                a.getCreatedAt(),
                a.getSubmittedAt(),
                "Admission processed successfully"
        );

        response.setAttachmentTypes(a.getDocuments().keySet().stream().sorted().toList());
        response.setDecisionAt(a.getDecisionAt());
        response.setDecisionBy(a.getDecisionBy());
        response.setDecisionReason(a.getDecisionReason());
        response.setConfirmedAt(a.getConfirmedAt());
        response.setHasSponsor(a.isHasSponsor());
        response.setAgreeTermsOfDides(a.isAgreeTermsOfDides());

        // Public application summaries do not expose confirmation codes.
        response.setConfirmationCode(null);

        return response;
    }

    // ==========================================
    // CREATE ADMISSION
    // ==========================================

    @Override
    public AdmissionResponse createAdmission(
            CreateAdmissionRequest request) {

        if (request.getEmail() == null
                || request.getEmail().isBlank()) {

            throw new IllegalArgumentException(
                    "Email address is required"
            );
        }

        String email = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);

        admissionRepository.findByPersonalInfoEmail(email)
                .ifPresent(admission -> {
                    throw new IllegalStateException(
                            "Admission already exists for email: " + email
                    );
                });

        Admission admission = new Admission();

        AdmissionPersonInfo personalInfo =
                new AdmissionPersonInfo();

        personalInfo.setEmail(email);
        personalInfo.setFirstname(request.getFirstname());
        personalInfo.setLastname(request.getLastname());

        admission.setPersonalInfo(personalInfo);
        admission.setStatus(AdmissionStatus.DRAFT);
        admission.setCurrentStep("personal_info");

        Admission saved = admissionRepository.save(admission);

        AdmissionResponse response = convertToResponse(saved);

        response.setMessage(
                "Admission application created successfully"
        );

        return response;
    }

    // ==========================================
    // PERSONAL INFORMATION
    // ==========================================

    @Override
    public AdmissionResponse updatePersonalInfo(
            Long admissionId,
            AdmissionPersonInfo personalInfo) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        if (personalInfo == null) {
            throw new IllegalArgumentException(
                    "Personal information is required"
            );
        }

        if (!hasValues(personalInfo.getEmail())) {
            throw new IllegalArgumentException("Email address is required");
        }
        String email = personalInfo.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (admissionRepository.findByPersonalInfoEmail(email).filter(other -> !other.getId().equals(admissionId)).isPresent()) {
            throw new IllegalStateException("An application already uses this email address");
        }
        personalInfo.setEmail(email);
        if (admission.getPersonalInfo() == null) {
            admission.setPersonalInfo(personalInfo);
        } else {
            org.springframework.beans.BeanUtils.copyProperties(personalInfo, admission.getPersonalInfo(),
                    "id", "uuid", "admission");
        }
        advanceCheckpoint(admission, "next_of_kin");

        Admission updated =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(updated);

        response.setMessage(
                "Personal information updated successfully"
        );

        return response;
    }

    // ==========================================
    // NEXT OF KIN
    // ==========================================

    @Override
    public AdmissionResponse updateNextOfKin(
            Long admissionId,
            AdmissionNextOfKin nextOfKin) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        if (nextOfKin == null) {
            throw new IllegalArgumentException(
                    "Next of kin information is required"
            );
        }

        if (admission.getNextOfKin() == null) {
            admission.setNextOfKin(nextOfKin);
        } else {
            org.springframework.beans.BeanUtils.copyProperties(nextOfKin, admission.getNextOfKin(),
                    "id", "uuid", "admission");
        }
        advanceCheckpoint(admission, "education");

        Admission updated =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(updated);

        response.setMessage(
                "Next of kin information updated successfully"
        );

        return response;
    }

    // ==========================================
    // EDUCATION BACKGROUND
    // ==========================================

    @Override
    public AdmissionResponse updateEducationBackgrounds(
            Long admissionId,
            List<AdmissionEdu> educationBackgrounds) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        if (educationBackgrounds == null
                || educationBackgrounds.isEmpty()) {

            throw new IllegalArgumentException(
                    "At least one education background is required"
            );
        }

        List<AdmissionEdu> oldRows = List.copyOf(admission.getEducationBackgrounds());
        List<AdmissionEdu> newRows = educationBackgrounds.stream()
                .map(input -> educationForApplication(admission, oldRows, input))
                .toList();
        admission.getEducationBackgrounds().clear();
        admission.getEducationBackgrounds().addAll(newRows);

        advanceCheckpoint(admission, "sponsor");

        Admission updated =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(updated);

        response.setMessage(
                "Education background updated successfully"
        );

        return response;
    }

    private AdmissionEdu educationForApplication(Admission admission, List<AdmissionEdu> oldRows,
                                                  AdmissionEdu input) {
        if (input == null || input.getQualificationType() == null) {
            throw new IllegalArgumentException("An education qualification is required");
        }
        if (switch (input.getQualificationType()) {
            case NTA4, NTA5, NTA6 -> true;
            default -> false;
        }) {
            if (input.getIndexNumber() == null || input.getIndexNumber().isBlank()
                    || input.getSchoolName() == null || input.getSchoolName().isBlank()) {
                throw new IllegalArgumentException("Enter the NACTVET registration number and awarding institution");
            }
        }
        AdmissionEdu education = new AdmissionEdu();
        education.setAdmission(admission);
        education.setQualificationType(input.getQualificationType());
        education.setFromYear(input.getFromYear());
        education.setToYear(input.getToYear());
        education.setIndexNumber(input.getIndexNumber());
        education.setSchoolName(input.getSchoolName());
        education.setCountry(input.getCountry());
        education.setDivision(input.getDivision());
        education.setPoints(input.getPoints());
        education.setAverageGrade(input.getAverageGrade());
        education.setExaminationType(input.getExaminationType());
        education.setExaminationYear(input.getExaminationYear());

        String subjects = input.getSubjectResults();
        if (subjects != null && !subjects.isBlank()) {
            if (subjects.length() > 12000) throw new IllegalArgumentException("Too many subject details");
            try {
                var grades = objectMapper.readValue(subjects, NectaSubjectResult[].class);
                if (grades == null || grades.length > 50 || java.util.Arrays.stream(grades).anyMatch(grade ->
                        grade == null || grade.subject() == null || grade.subject().length() > 120
                                || grade.grade() == null || grade.grade().length() > 20)) {
                    throw new IllegalArgumentException("Invalid subject grades");
                }
                education.setSubjectResults(objectMapper.writeValueAsString(grades));
                education.setVerificationStatus("APPLICANT_PROVIDED");
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("Invalid subject grades", e);
            }
        }

        oldRows.stream().filter(existing ->
                "NECTA_PUBLIC_RESULTS".equals(existing.getResultSource())
                        && existing.getQualificationType() == input.getQualificationType()
                        && Objects.equals(existing.getIndexNumber(), input.getIndexNumber())
                        && Objects.equals(existing.getToYear(), input.getToYear()))
                .findFirst().ifPresent(existing -> {
                    education.setNectaResultFound(existing.isNectaResultFound());
                    education.setNectaVerified(existing.isNectaVerified());
                    education.setResultSource(existing.getResultSource());
                    education.setResultSourceUrl(existing.getResultSourceUrl());
                    education.setResultsRetrievedAt(existing.getResultsRetrievedAt());
                    education.setVerificationStatus(existing.getVerificationStatus());
                    education.setExaminationType(existing.getExaminationType());
                    education.setExaminationYear(existing.getExaminationYear());
                    education.setSchoolName(existing.getSchoolName());
                    education.setCountry(existing.getCountry());
                    education.setDivision(existing.getDivision());
                    education.setPoints(existing.getPoints());
                    education.setAverageGrade(existing.getAverageGrade());
                    education.setSubjectResults(existing.getSubjectResults());
                });
        return education;
    }

    // ==========================================
    // SPONSOR INFORMATION
    // ==========================================

    @Override
    public AdmissionResponse updateSponsor(
            Long admissionId,
            AdmissionSponsor sponsor,
            boolean hasSponsor) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        admission.setHasSponsor(hasSponsor);

        if (hasSponsor) {

            if (sponsor == null) {
                throw new IllegalArgumentException(
                        "Sponsor details are required"
                );
            }

            sponsor.setInstitutionName(
                    "Dodoma Institute of Development "
                            + "and Entrepreneurship Studies-DIDES"
            );

            AdmissionSponsor savedSponsor = admission.getSponsor();
            if (savedSponsor == null) {
                savedSponsor = new AdmissionSponsor();
                admission.setSponsor(savedSponsor);
            }
            org.springframework.beans.BeanUtils.copyProperties(sponsor, savedSponsor, "id", "uuid", "admission");

        } else {

            admission.setSponsor(null);
        }

        advanceCheckpoint(admission, "course_selection");

        Admission updated =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(updated);

        response.setMessage(
                "Sponsor information updated successfully"
        );

        return response;
    }

    // ==========================================
    // COURSE SELECTION
    // ==========================================

    @Override
    public AdmissionResponse updateCourseSelection(
            Long admissionId,
            CourseSelectionRequest request) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        if (request == null
                || request.getSelectedCourseIds() == null
                || request.getSelectedCourseIds().isEmpty()) {

            throw new IllegalArgumentException(
                    "At least one course must be selected"
            );
        }

        applyCourseSelection(
                admission,
                request.getSelectedCourseIds()
        );

        advanceCheckpoint(admission, "review");

        Admission updated =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(updated);

        response.setMessage(
                "Course selection updated successfully"
        );

        return response;
    }

    // ==========================================
    // SUBMIT ADMISSION
    // ==========================================

    @Override
    public AdmissionResponse submitAdmission(
            Long admissionId,
            boolean agreeTermsOfDides,
            java.util.Map<String, org.springframework.web.multipart.MultipartFile> documents) {

        Admission admission = findAdmission(admissionId);

        ensureDraft(admission);

        if (!agreeTermsOfDides) {

            throw new IllegalArgumentException(
                    "You must accept the DIDES terms and conditions"
            );
        }

        if (!validateAdmissionCompletion(admissionId)) {

            throw new IllegalStateException(
                    "Cannot submit incomplete admission. "
                            + "Please complete all required steps."
            );
        }

        validateCourses(admission, admission.getSelectedCourses().stream().map(AdmissionSelectedCourse::getCourse).toList());
        var required = new java.util.LinkedHashSet<String>();
        required.add("BIRTH");
        for (AdmissionEdu education : admission.getEducationBackgrounds()) {
            switch (education.getQualificationType()) {
                case CSEE, ACSEE -> required.add("CSEE");
                case NTA4 -> required.add("NTA4");
                case NTA5 -> required.add("NTA5");
                case NTA6 -> required.add("NTA6");
                default -> { }
            }
            if (education.getQualificationType() == QualificationType.ACSEE) required.add("ACSEE");
        }
        if (!documents.keySet().equals(required)) {
            throw new IllegalArgumentException("Upload the required documents: " + String.join(", ", required));
        }
        for (String type : required) {
            var file = documents.get(type);
            if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024) {
                throw new IllegalArgumentException(type + " must be a PDF of at most 2 MB");
            }
            try {
                byte[] bytes = file.getBytes();
                if (bytes.length < 5 || !new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
                    throw new IllegalArgumentException(type + " must be a PDF");
                }
                admission.getDocuments().put(type, bytes);
            } catch (java.io.IOException ex) {
                throw new IllegalArgumentException("Could not read " + type, ex);
            }
        }

        admission.setAgreeTermsOfDides(true);
        admission.setStatus(AdmissionStatus.SUBMITTED);
        admission.setSubmittedAt(LocalDateTime.now());

        Admission saved =
                admissionRepository.save(admission);

        AdmissionResponse response =
                convertToResponse(saved);

        response.setMessage(
                "Admission submitted successfully! "
                        + "Your application number is: "
                        + saved.getApplicationNumber()
        );

        return response;
    }

    // ==========================================
    // APPROVE ADMISSION AND SEND EMAIL
    // ==========================================

    @Override
    public AdmissionResponse approveAdmission(
            Long admissionId,
            String approvedByEmail,
            String reason) {

        Admission admission = findForConfirmation(admissionId);

        if (admission.getStatus()
                != AdmissionStatus.SUBMITTED) {

            throw new IllegalStateException(
                    "Only SUBMITTED admissions can be approved. "
                            + "Current status: "
                            + admission.getStatus()
            );
        }

        if (approvedByEmail == null
                || approvedByEmail.isBlank()) {

            throw new IllegalArgumentException(
                    "Approving officer is required"
            );
        }

        validateApplicantEmail(admission);

        // Generate confirmation code.
        String confirmationCode =
                generateConfirmationCode();

        // Update admission decision.
        admission.setStatus(AdmissionStatus.APPROVED);
        admission.setDecisionAt(LocalDateTime.now());
        admission.setDecisionBy(approvedByEmail);
        admission.setDecisionReason(
                reason == null ? null : reason.trim()
        );

        admission.setConfirmationCode(confirmationCode);

        Admission saved =
                admissionRepository.save(admission);

        return convertToResponse(saved);
    }

    @Override
    public AdmissionEmailEvent approvalEmail(Long admissionId) {
        Admission admission = findForConfirmation(admissionId);
        if (admission.getStatus() != AdmissionStatus.APPROVED
                || admission.getConfirmationCode() == null || admission.getConfirmationCode().isBlank()) {
            throw new IllegalStateException("An approved offer awaiting confirmation is required");
        }

        validateApplicantEmail(admission);
        if (!admission.getConfirmationCode().matches("[0-9]{6}")) {
            admission.setConfirmationCode(generateConfirmationCode());
        }
        return new AdmissionEmailEvent(
                AdmissionEmailEvent.Type.APPROVED,
                admission.getPersonalInfo().getEmail(),
                getStudentFullName(admission),
                admission.getApplicationNumber(),
                admission.getConfirmationCode(),
                admission.getDecisionReason(),
                null,
                admission.getPersonalInfo().getMobileNumber()
        );
    }

    // ==========================================
    // REJECT ADMISSION AND SEND EMAIL
    // ==========================================

    @Override
    public AdmissionResponse rejectAdmission(
            Long admissionId,
            String rejectedByEmail,
            String reason) {

        Admission admission = findAdmission(admissionId);

        if (admission.getStatus()
                != AdmissionStatus.SUBMITTED) {

            throw new IllegalStateException(
                    "Only SUBMITTED admissions can be rejected. "
                            + "Current status: "
                            + admission.getStatus()
            );
        }

        if (rejectedByEmail == null
                || rejectedByEmail.isBlank()) {

            throw new IllegalArgumentException(
                    "Rejecting officer is required"
            );
        }

        if (reason == null || reason.isBlank()) {

            throw new IllegalArgumentException(
                    "A rejection reason is required"
            );
        }

        validateApplicantEmail(admission);

        admission.setStatus(AdmissionStatus.REJECTED);
        admission.setDecisionAt(LocalDateTime.now());
        admission.setDecisionBy(rejectedByEmail);
        admission.setDecisionReason(reason.trim());

        admission.setConfirmationCode(null);

        Admission saved =
                admissionRepository.save(admission);

        // Send rejection email after successful transaction.
        eventPublisher.publishEvent(
                new AdmissionEmailEvent(
                        AdmissionEmailEvent.Type.REJECTED,
                        saved.getPersonalInfo().getEmail(),
                        getStudentFullName(saved),
                        saved.getApplicationNumber(),
                        null,
                        saved.getDecisionReason(),
                        null,
                        null
                )
        );

        AdmissionResponse response =
                convertToResponse(saved);

        response.setMessage(
                "Admission rejected successfully. "
                        + "Rejection email notification initiated."
        );

        return response;
    }

    // ==========================================
    // CONFIRM ADMISSION
    // ==========================================

    @Override
    @Transactional(noRollbackFor = ConfirmationAttemptException.class)
    public AdmissionResponse confirmAdmission(
            Long admissionId,
            String confirmationCode, String password) {

        Admission admission = findForConfirmation(admissionId);

        if (admission.getStatus()
                != AdmissionStatus.APPROVED) {

            throw new IllegalStateException(
                    "Only APPROVED admissions can be confirmed. "
                            + "Current status: "
                            + admission.getStatus()
            );
        }

        if (confirmationCode == null || !confirmationCode.matches("[0-9]{6}")) {
            throw new IllegalArgumentException("Enter a six-digit confirmation code");
        }

        LocalDateTime now = LocalDateTime.now();
        if (admission.getConfirmationRetryAt() != null && now.isBefore(admission.getConfirmationRetryAt())) {
            throw new ConfirmationAttemptException(true);
        }
        if (admission.getConfirmationRetryAt() != null) {
            admission.setConfirmationRetryAt(null);
            admission.setConfirmationFailures(0);
        }
        if (!confirmationCode.equals(admission.getConfirmationCode())) {
            int failures = admission.getConfirmationFailures() + 1;
            admission.setConfirmationFailures(failures);
            if (failures >= 5) {
                admission.setConfirmationRetryAt(now.plusMinutes(15));
            }
            throw new ConfirmationAttemptException(failures >= 5);
        }
        admission.setConfirmationFailures(0);

        validateApplicantEmail(admission);

        // Create student account and student profile.
        enrollStudentFromAdmission(admission, password);

        // Confirm admission only after successful enrollment.
        admission.setStatus(AdmissionStatus.CONFIRMED);
        admission.setConfirmedAt(LocalDateTime.now());

        // Invalidate confirmation code after use.
        admission.setConfirmationCode(null);

        Admission saved =
                admissionRepository.save(admission);

        // Send registration instructions.
        eventPublisher.publishEvent(
                new AdmissionEmailEvent(
                        AdmissionEmailEvent.Type.CONFIRMED,
                        saved.getPersonalInfo().getEmail(),
                        getStudentFullName(saved),
                        saved.getApplicationNumber(),
                        null,
                        null,
                        null,
                        null
                )
        );

        AdmissionResponse response =
                convertToResponse(saved);

        response.setMessage(
                "Admission confirmed successfully. "
                        + "Sign in to complete student registration after finance clearance."
        );

        return response;
    }

    // ==========================================
    // AUTOMATIC STUDENT ENROLLMENT
    // ==========================================

    private void enrollStudentFromAdmission(
            Admission admission, String password) {

        if (admission.getPersonalInfo() == null) {

            throw new IllegalStateException(
                    "Applicant personal information is missing"
            );
        }

        if (admission.getSelectedCourses() == null
                || admission.getSelectedCourses().isEmpty()) {

            throw new IllegalStateException(
                    "No course selected for this admission"
            );
        }

        String email =
                admission.getPersonalInfo().getEmail();

        // ------------------------------------------
        // STEP 1: FIND OR CREATE STUDENT ACCOUNT
        // ------------------------------------------

        Users user = userRepo.findByEmail(email);

        if (user == null) {

            user = new Users();

            user.setFirstname(
                    admission.getPersonalInfo().getFirstname()
            );

            user.setLastname(
                    admission.getPersonalInfo().getLastname()
            );

            user.setEmail(email);

            if (password == null || password.length() < 12
                    || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                throw new IllegalArgumentException("Choose a password of at least 12 characters and at most 72 UTF-8 bytes");
            }
            user.setPassword(passwordEncoder.encode(password));

            user.setRole(Roles.STUDENT);

            user = userRepo.save(user);

        } else if (user.getRole() != Roles.STUDENT) {

            throw new IllegalStateException(
                    "This email belongs to a non-student account"
            );
        }

        // ------------------------------------------
        // STEP 2: CHECK EXISTING STUDENT PROFILE
        // ------------------------------------------

        var existingProfile =
                studentProfileRepo.findByUserId(user.getId());

        if (existingProfile.isPresent()) {
            return;
        }

        // ------------------------------------------
        // STEP 3: GET FIRST PRIORITY COURSE
        // ------------------------------------------

        AdmissionCourses assignedCourse =
                admission.getSelectedCourses()
                        .stream()
                        .min(
                                Comparator.comparingInt(
                                        AdmissionSelectedCourse
                                                ::getPriorityOrder
                                )
                        )
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "No assigned course found"
                                )
                        )
                        .getCourse();

        // ------------------------------------------
        StudentProfile profile = new StudentProfile();

        profile.setUser(user);
        profile.setCourse(assignedCourse);
        profile.setCurrentYear(1);
        profile.setCurrentSemester(1);
        profile.setEnrolledAt(LocalDate.now());

        studentProfileRepo.save(profile);

    }

    // ==========================================
    // GET ADMISSION BY ID
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public AdmissionResponse getAdmissionById(
            Long admissionId) {

        Admission admission = findAdmission(admissionId);

        return convertToResponse(admission);
    }

    // ==========================================
    // GET ADMISSION BY EMAIL
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public AdmissionResponse getAdmissionByEmail(
            String email) {

        if (email == null || email.isBlank()) {

            throw new IllegalArgumentException(
                    "Email address is required"
            );
        }

        Admission admission =
                admissionRepository
                        .findByPersonalInfoEmail(email.trim())
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Admission not found with email: "
                                                + email
                                )
                        );

        return convertToResponse(admission);
    }

// ==========================================
// RETRIEVE AND SAVE NECTA RESULTS
// ==========================================

    @Override
    public NectaResultResponse retrieveNectaResults(
            Long admissionId,
            NectaResultRequest request) {

        Admission admission = admissionRepository
                .findById(admissionId)
                .orElseThrow(() ->
                        new jakarta.persistence.EntityNotFoundException(
                                "Admission not found"
                        )
                );

        if (admission.getStatus() != AdmissionStatus.DRAFT) {

            throw new IllegalStateException(
                    "Education information can only be "
                            + "updated for DRAFT admissions"
            );
        }

        // Retrieve examination results from NECTA.
        NectaResultResponse result =
                nectaService.retrieveResults(request);

        if (!result.found()) {
            return result;
        }

        // Map NECTA examination to DIDES qualification.
        QualificationType qualificationType =
                switch (request.examinationType()) {

                    case PSLE -> QualificationType.PSLE;
                    case FTNA -> QualificationType.FTNA;
                    case QT -> QualificationType.QT;

                    case CSEE -> QualificationType.CSEE;

                    case ACSEE -> QualificationType.ACSEE;
                };

        // Find existing education record.
        // Prevent duplicate qualifications.
        AdmissionEdu education =
                admission.getEducationBackgrounds()
                        .stream()
                        .filter(item ->
                                item.getQualificationType()
                                        == qualificationType
                        )
                        .findFirst()
                        .orElseGet(() -> {

                            AdmissionEdu newEducation =
                                    new AdmissionEdu();

                            newEducation.setAdmission(admission);

                            newEducation.setQualificationType(
                                    qualificationType
                            );

                            admission.getEducationBackgrounds()
                                    .add(newEducation);

                            return newEducation;
                        });

        // Populate education information.
        education.setQualificationType(qualificationType);

        education.setExaminationType(
                result.examinationType()
        );

        education.setExaminationYear(
                result.examinationYear()
        );

        education.setIndexNumber(
                result.examinationNumber()
        );

        education.setToYear(
                result.examinationYear()
        );

        education.setSchoolName(
                result.schoolName()
        );

        education.setCountry("Tanzania");

        education.setDivision(
                result.division()
        );

        education.setPoints(
                result.points()
        );

        education.setAverageGrade(
                result.averageGrade()
        );

        // Store source and verification metadata.
        education.setResultSource(
                result.source()
        );

        education.setResultSourceUrl(
                result.sourceUrl()
        );

        education.setVerificationStatus(
                result.verificationStatus()
        );

        education.setNectaResultFound(true);

        // Public results do not prove applicant identity.
        education.setNectaVerified(false);

        education.setResultsRetrievedAt(
                LocalDateTime.now()
        );

        // Convert subject grades to JSON for storage.
        try {

            String subjectsJson =
                    objectMapper.writeValueAsString(
                            result.subjects()
                    );

            education.setSubjectResults(subjectsJson);

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "Failed to process examination subjects",
                    e
            );
        }

        admissionRepository.save(admission);

        return result;
    }

    // ==========================================
    // GET ALL ADMISSIONS
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public List<AdmissionResponse> getAllAdmissions() {

        return admissionRepository.findAll()
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    // ==========================================
    // VALIDATE ADMISSION COMPLETION
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public boolean validateAdmissionCompletion(
            Long admissionId) {

        Admission admission = findAdmission(admissionId);

        return "review".equals(nextDraftStep(admission));
    }

    private static final List<String> DRAFT_STEPS = List.of(
            "personal_info", "next_of_kin", "education", "sponsor", "course_selection", "review");

    private void advanceCheckpoint(Admission admission, String step) {
        if (DRAFT_STEPS.indexOf(step) > DRAFT_STEPS.indexOf(Objects.toString(admission.getCurrentStep(), ""))) {
            admission.setCurrentStep(step);
        }
    }

    private String nextDraftStep(Admission admission) {
        var person = admission.getPersonalInfo();
        if (person == null || person.getDateOfBirth() == null || person.getSex() == null
                || person.getMaritalStatus() == null
                || !hasValues(person.getFirstname(), person.getLastname(), person.getEmail(), person.getCitizenship(),
                        person.getHomeAddress(), person.getMobileNumber())) {
            return "personal_info";
        }
        var kin = admission.getNextOfKin();
        if (kin == null || !hasValues(kin.getName(), kin.getMobileNumber(), kin.getResidence(), kin.getRelationship())) {
            return "next_of_kin";
        }
        if (admission.getEducationBackgrounds().isEmpty()) return "education";

        var selected = admission.getSelectedCourses();
        if (admission.isHasSponsor() && admission.getSponsor() == null
                || admission.getSponsor() == null && selected.isEmpty()
                    && DRAFT_STEPS.indexOf(Objects.toString(admission.getCurrentStep(), "")) < DRAFT_STEPS.indexOf("course_selection")) {
            return "sponsor";
        }
        if (selected.isEmpty()) return "course_selection";
        try {
            validateCourses(admission, selected.stream().map(AdmissionSelectedCourse::getCourse).toList());
        } catch (IllegalArgumentException ex) {
            return "course_selection";
        }
        return "review";
    }

    private static boolean hasValues(String... values) {
        return java.util.Arrays.stream(values).allMatch(value -> value != null && !value.isBlank());
    }

    // ==========================================
    // APPLY COURSE SELECTION
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public byte[] getDocument(Long admissionId, String type) {
        byte[] document = findAdmission(admissionId).getDocuments().get(type);
        if (document == null) throw new EntityNotFoundException("Document not found");
        return document;
    }

    private void validateCourses(Admission admission, List<AdmissionCourses> courses) {
        var qualifications = admission.getEducationBackgrounds().stream()
                .map(AdmissionEdu::getQualificationType).toList();
        boolean diploma = qualifications.stream().anyMatch(type -> switch (type) {
            case ACSEE, NTA4, NTA5, NTA6 -> true;
            default -> false;
        });
        boolean certificate = diploma || qualifications.contains(QualificationType.CSEE);
        for (AdmissionCourses course : courses) {
            String type = Objects.toString(course.getCourseType(), "").trim().toUpperCase(java.util.Locale.ROOT);
            boolean eligible = switch (type) {
                case "VETA", "SHORT" -> !qualifications.isEmpty();
                case "CERTIFICATE" -> certificate;
                case "DIPLOMA" -> diploma;
                default -> false;
            };
            if (!Boolean.TRUE.equals(course.getActive()) || !eligible) {
                throw new IllegalArgumentException("The declared qualifications do not qualify for " + course.getCourseName());
            }
        }
    }

    private void applyCourseSelection(
            Admission admission,
            List<Long> selectedCourseIds) {

        if (selectedCourseIds == null
                || selectedCourseIds.isEmpty()) {

            throw new IllegalArgumentException(
                    "At least one course must be selected"
            );
        }

        List<Long> uniqueCourseIds =
                selectedCourseIds.stream()
                        .distinct()
                        .toList();

        if (uniqueCourseIds.size()
                != selectedCourseIds.size()) {

            throw new IllegalArgumentException(
                    "Duplicate course selections are not allowed"
            );
        }

        List<AdmissionCourses> courses =
                coursesRepository.findAllById(uniqueCourseIds);

        if (courses.size() != uniqueCourseIds.size()) {

            throw new IllegalArgumentException(
                    "One or more selected courses were not found"
            );
        }

        if (courses.stream().anyMatch(
                course -> !Boolean.TRUE.equals(course.getActive())
        )) {

            throw new IllegalStateException(
                    "Cannot select inactive courses"
            );
        }

        validateCourses(admission, courses);
        selectedCourseRepository.deleteByAdmission(admission);

        admission.getSelectedCourses().clear();

        List<AdmissionSelectedCourse> selected =
                new ArrayList<>();

        // Preserve the student's original course priority.
        for (int i = 0; i < uniqueCourseIds.size(); i++) {

            Long courseId = uniqueCourseIds.get(i);

            AdmissionCourses course = courses.stream()
                    .filter(c -> courseId.equals(c.getId()))
                    .findFirst()
                    .orElseThrow(() ->
                            new EntityNotFoundException(
                                    "Course not found: " + courseId
                            )
                    );

            AdmissionSelectedCourse selectedCourse =
                    new AdmissionSelectedCourse();

            selectedCourse.setAdmission(admission);
            selectedCourse.setCourse(course);
            selectedCourse.setPriorityOrder(i + 1);

            selected.add(selectedCourse);
        }

        admission.getSelectedCourses().addAll(selected);
    }

    // ==========================================
    // FIND ADMISSION HELPER
    // ==========================================

    private Admission findAdmission(Long admissionId) {

        return admissionRepository.findById(admissionId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Admission not found with id: "
                                        + admissionId
                        )
                );
    }

    // ==========================================
    // PREVENT MODIFICATION AFTER SUBMISSION
    // ==========================================

    private void ensureDraft(Admission admission) {

        if (admission.getStatus() != AdmissionStatus.DRAFT) {

            throw new IllegalStateException(
                    "Only DRAFT admissions can be modified. "
                            + "Current status: "
                            + admission.getStatus()
            );
        }
    }

    // ==========================================
    // VALIDATE APPLICANT EMAIL
    // ==========================================

    private void validateApplicantEmail(Admission admission) {

        if (admission.getPersonalInfo() == null
                || admission.getPersonalInfo().getEmail() == null
                || admission.getPersonalInfo().getEmail().isBlank()) {

            throw new IllegalStateException(
                    "Applicant email address is missing"
            );
        }
    }

    // ==========================================
    // GET STUDENT FULL NAME
    // ==========================================

    private String getStudentFullName(Admission admission) {

        AdmissionPersonInfo info =
                admission.getPersonalInfo();

        String firstName = info.getFirstname() == null
                ? ""
                : info.getFirstname();

        String lastName = info.getLastname() == null
                ? ""
                : info.getLastname();

        return (firstName + " " + lastName).trim();
    }

    private Admission findForConfirmation(Long admissionId) {
        return admissionRepository.lockForConfirmation(admissionId)
                .flatMap(admissionRepository::findById)
                .orElseThrow(() -> new EntityNotFoundException("Admission not found"));
    }

    private String generateConfirmationCode() {
        return String.format(Locale.ROOT, "%06d", CONFIRMATION_RANDOM.nextInt(1_000_000));
    }
}
