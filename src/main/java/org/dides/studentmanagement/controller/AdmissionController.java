
package org.dides.studentmanagement.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.service.AdmissionService;
import org.dides.studentmanagement.service.AdmissionEmailService;
import org.dides.studentmanagement.service.AdmissionSmsService;
import org.dides.studentmanagement.service.ConfirmationAttemptException;
import org.dides.studentmanagement.events.AdmissionEmailEvent;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import jakarta.validation.Valid;
import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admissions")
public class AdmissionController {

    private static final String REVIEW_ACCESS = "!hasRole('STUDENT') and hasAuthority('ADMISSION_READ')";

    private final AdmissionService admissionService;
    private final AdmissionEmailService admissionEmailService;
    private final AdmissionSmsService admissionSmsService;
    private final org.dides.studentmanagement.service.JWTService jwtService;

    // =====================================================
    // 1. START ADMISSION APPLICATION
    // =====================================================

    @PostMapping("/Start")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_CREATE')")
    public ResponseEntity<?> createAdmission(
            @RequestBody CreateAdmissionRequest request) {

        try {
            AdmissionResponse response =
                    admissionService.createAdmission(request);
            response.setApplicationAccessToken(jwtService.applicationAccessToken(response.getAdmissionId()));

            return ResponseEntity
                    .status(HttpStatus.CREATED)
                    .body(response);

        } catch (RuntimeException e) {
            return handleException("Create admission", e);
        }
    }

    // =====================================================
    // 2. PERSONAL INFORMATION
    // =====================================================

    @PutMapping("/{admissionId}/personal-info")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updatePersonalInfo(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody AdmissionPersonInfo personalInfo) {

        return execute(
                "Update personal information",
                () -> admissionService.updatePersonalInfo(
                        admissionId,
                        personalInfo
                )
        );
    }

    // =====================================================
    // 3. NEXT OF KIN
    // =====================================================

    @PutMapping("/{admissionId}/next-of-kin")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateNextOfKin(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody AdmissionNextOfKin nextOfKin) {

        return execute(
                "Update next of kin",
                () -> admissionService.updateNextOfKin(
                        admissionId,
                        nextOfKin
                )
        );
    }

    // =====================================================
    // 4. EDUCATION BACKGROUND
    // =====================================================

    @PutMapping("/{admissionId}/education")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateEducationBackgrounds(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody List<AdmissionEdu> educationBackgrounds) {

        if (educationBackgrounds == null ||
                educationBackgrounds.isEmpty()) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "At least one education qualification is required"
            );
        }

        return execute(
                "Update education background",
                () -> admissionService.updateEducationBackgrounds(
                        admissionId,
                        educationBackgrounds
                )
        );
    }


// ==========================================
// RETRIEVE NECTA EDUCATION RESULTS
// ==========================================

    @PostMapping("/{admissionId}/education/necta")
    @PreAuthorize("hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> retrieveNectaResults(
            @PathVariable Long admissionId,
            @Valid @RequestBody NectaResultRequest request) {

        try {

            NectaResultResponse result =
                    admissionService.retrieveNectaResults(
                            admissionId,
                            request
                    );

            if (result.found()) {

                return ResponseEntity.ok(result);
            }

            if ("UNAVAILABLE".equals(
                    result.verificationStatus())) {

                return ResponseEntity
                        .status(503)
                        .body(result);
            }

            return ResponseEntity
                    .status(404)
                    .body(result);

        } catch (jakarta.persistence.EntityNotFoundException e) {

            return ResponseEntity.status(404).body(
                    java.util.Map.of(
                            "message", e.getMessage()
                    )
            );

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest().body(
                    java.util.Map.of(
                            "message", e.getMessage()
                    )
            );

        } catch (IllegalStateException e) {

            return ResponseEntity.status(409).body(
                    java.util.Map.of(
                            "message", e.getMessage()
                    )
            );
        }
    }

    // =====================================================
    // 5. SPONSOR INFORMATION
    // =====================================================

    @PutMapping("/{admissionId}/sponsor")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateSponsor(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody SponsorStepRequest request) {

        if (request.isHasSponsor() &&
                request.getSponsor() == null) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Sponsor information is required"
            );
        }

        return execute(
                "Update sponsor information",
                () -> admissionService.updateSponsor(
                        admissionId,
                        request.getSponsor(),
                        request.isHasSponsor()
                )
        );
    }

    // =====================================================
    // 6. COURSE SELECTION
    // =====================================================

    @PutMapping("/{admissionId}/courses")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateCourseSelection(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody CourseSelectionRequest request) {

        return execute(
                "Update course selection",
                () -> admissionService.updateCourseSelection(
                        admissionId,
                        request
                )
        );
    }

    // =====================================================
    // 7. SUBMIT ADMISSION APPLICATION
    // =====================================================

    @PostMapping(path = "/{admissionId}/submit", consumes = "multipart/form-data")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> submitAdmission(
            @PathVariable("admissionId") Long admissionId,
            @RequestPart("application") SubmitAdmissionRequest request,
            org.springframework.web.multipart.MultipartHttpServletRequest uploads) {

        if (!request.isAgreeTermsOfDides()) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    "You must agree to the DIDES terms and conditions"
            );
        }

        try {
            log.info(
                    "Submitting admission ID: {}",
                    admissionId
            );

            var documents = new java.util.HashMap<>(uploads.getFileMap());
            documents.remove("application");
            var response = admissionService.submitAdmission(
                    admissionId,
                    request.isAgreeTermsOfDides(),
                    documents
            );

            log.info(
                    "Admission {} submitted successfully",
                    admissionId
            );

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return handleException(
                    "Submit admission " + admissionId,
                    e
            );
        }
    }

    // =====================================================
    // 8. APPROVE ADMISSION
    // Authorized staff: ADMISSION_APPROVE
    // =====================================================

    @PutMapping("/{admissionId}/approve")
    @PreAuthorize("hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> approve(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody(required = false) DecisionRequest request,
            Principal principal,
            HttpServletRequest httpRequest) {

        if (principal == null) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required to approve admission"
            );
        }

        String approvedBy = principal.getName();

        String reason = request != null
                ? request.getReason()
                : null;

        if (reason != null) {
            reason = reason.trim();

            if (reason.isEmpty()) {
                reason = null;
            }
        }

        try {
            log.info(
                    "Approval requested: admissionId={}, approvedBy={}",
                    admissionId,
                    approvedBy
            );

            var response = admissionService.approveAdmission(
                    admissionId,
                    approvedBy,
                    reason
            );

            log.info(
                    "Admission {} approved successfully by {}",
                    admissionId,
                    approvedBy
            );

            var offer = admissionService.approvalEmail(admissionId);
            boolean emailSent = deliverApprovalEmail(offer, httpRequest);
            boolean smsEnabled = admissionSmsService.enabled();
            boolean smsSent = smsEnabled && deliverApprovalSms(offer);
            response.setApprovalEmailSent(emailSent);
            response.setApprovalSmsSent(smsEnabled ? smsSent : null);
            String delivery = "Application approved. Email " + (emailSent ? "accepted." : "could not be sent.");
            if (smsEnabled) delivery += smsSent ? " SMS accepted by Beem." : " SMS could not be sent.";
            if (!emailSent && !smsSent) delivery += " The applicant can use their private confirmation link.";
            response.setMessage(delivery);
            httpRequest.setAttribute("audit.detail", delivery);
            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return handleException(
                    "Approve admission " + admissionId,
                    e
            );
        }
    }

    public record OfferAccess(String accessToken) {}

    @PostMapping("/confirmation-offer")
    public ResponseEntity<?> confirmationOffer(@RequestBody OfferAccess access) {
        long admissionId;
        try {
            admissionId = jwtService.applicationIdFromAccessToken(access.accessToken());
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ex) {
            return error(HttpStatus.FORBIDDEN, "The private application link is invalid or expired.");
        }

        try {
            var admission = admissionService.getAdmissionById(admissionId);
            var body = new java.util.LinkedHashMap<String, Object>();
            body.put("admissionId", admissionId);
            body.put("applicationNumber", admission.getApplicationNumber());
            body.put("status", admission.getStatus());
            body.put("currentStep", admission.getCurrentStep());
            if (admission.getPersonalInfo() != null) body.put("email", admission.getPersonalInfo().getEmail());
            if ("APPROVED".equals(admission.getStatus())) {
                body.put("confirmationCode", admissionService.approvalEmail(admissionId).confirmationCode());
            }
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(body);
        } catch (RuntimeException ex) {
            return handleException("Open private admission offer", ex);
        }
    }

    @PostMapping("/{admissionId}/confirmation-link")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> issueConfirmationLink(@PathVariable Long admissionId) {
        try {
            admissionService.approvalEmail(admissionId);
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(new OfferAccess(jwtService.applicationAccessToken(admissionId)));
        } catch (RuntimeException ex) {
            return handleException("Issue private confirmation link", ex);
        }
    }

    @PostMapping("/{admissionId}/resend-approval-email")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> resendApprovalEmail(@PathVariable Long admissionId, HttpServletRequest request) {
        try {
            AdmissionEmailEvent email = admissionService.approvalEmail(admissionId);
            if (!deliverApprovalEmail(email, request)) {
                return error(HttpStatus.BAD_GATEWAY, "The mail service could not send the confirmation email. Try again.");
            }
            return ResponseEntity.ok(Map.of("message", "Confirmation email sent."));
        } catch (RuntimeException ex) {
            return handleException("Resend approval email for admission " + admissionId, ex);
        }
    }

    @PostMapping("/{admissionId}/resend-approval-sms")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> resendApprovalSms(@PathVariable Long admissionId, HttpServletRequest request) {
        if (!admissionSmsService.enabled()) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "Admission SMS is not enabled.");
        }
        try {
            boolean accepted = deliverApprovalSms(admissionService.approvalEmail(admissionId));
            request.setAttribute("audit.detail", accepted ? "Confirmation SMS accepted by Beem" : "Confirmation SMS could not be sent");
            return accepted ? ResponseEntity.ok(Map.of("message", "Confirmation SMS accepted by Beem."))
                    : error(HttpStatus.BAD_GATEWAY, "SMS could not be sent. Check the applicant's mobile number and Beem settings.");
        } catch (RuntimeException ex) {
            return handleException("Resend approval SMS for admission " + admissionId, ex);
        }
    }

    private boolean deliverApprovalSms(AdmissionEmailEvent offer) {
        try {
            admissionSmsService.send(offer);
            return true;
        } catch (RuntimeException ex) {
            // The provider exception may contain private message or recipient details.
            log.warn("SMS delivery failed for application {} ({})", offer.applicationNumber(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private boolean deliverApprovalEmail(AdmissionEmailEvent email, HttpServletRequest request) {
        try {
            admissionEmailService.send(email);
            request.setAttribute("audit.detail", "Confirmation email accepted by mail server");
            return true;
        } catch (Exception ex) {
            log.error("Confirmation email delivery failed for application {}", email.applicationNumber(), ex);
            request.setAttribute("audit.detail", "Confirmation email delivery failed");
            return false;
        }
    }

    // =====================================================
    // 9. REJECT ADMISSION
    // Rejection reason is mandatory
    // =====================================================

    @PutMapping("/{admissionId}/reject")
    @PreAuthorize("hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> reject(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody DecisionRequest request,
            Principal principal) {

        if (principal == null) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required to reject admission"
            );
        }

        if (request == null ||
                request.getReason() == null ||
                request.getReason().isBlank()) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "A rejection reason is required"
            );
        }

        String rejectedBy = principal.getName();
        String reason = request.getReason().trim();

        try {
            log.info(
                    "Rejection requested: admissionId={}, rejectedBy={}",
                    admissionId,
                    rejectedBy
            );

            var response = admissionService.rejectAdmission(
                    admissionId,
                    rejectedBy,
                    reason
            );

            log.info(
                    "Admission {} rejected successfully by {}",
                    admissionId,
                    rejectedBy
            );

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return handleException(
                    "Reject admission " + admissionId,
                    e
            );
        }
    }

    // =====================================================
    // 10. CONFIRM ADMISSION
    // =====================================================

    @PostMapping("/{admissionId}/confirm")
    @PreAuthorize("isAnonymous() or hasRole('STUDENT') or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<?> confirm(
            @PathVariable("admissionId") Long admissionId,
            @RequestBody ConfirmAdmissionRequest request) {

        if (request.getConfirmationCode() == null ||
                !request.getConfirmationCode().trim().matches("[0-9]{6}")) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Enter a six-digit confirmation code."
            );
        }

        try {
            var response = admissionService.confirmAdmission(
                    admissionId,
                    request.getConfirmationCode().trim(),
                    request.getPassword()
            );

            log.info(
                    "Admission {} confirmed successfully",
                    admissionId
            );

            return ResponseEntity.ok(response);

        } catch (ConfirmationAttemptException ex) {
            return error(ex.isThrottled() ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_REQUEST, ex.getMessage());
        } catch (RuntimeException e) {
            return handleException(
                    "Confirm admission " + admissionId,
                    e
            );
        }
    }

    // =====================================================
    // 11. GET ADMISSION BY ID
    // =====================================================

    @GetMapping("/review/{admissionId}/attachments/{type}")
    @PreAuthorize(REVIEW_ACCESS)
    public ResponseEntity<byte[]> downloadDocument(@PathVariable Long admissionId, @PathVariable String type) {
        try {
            return ResponseEntity.ok()
                    .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                    .header("Content-Disposition", "attachment; filename=\"qualification.pdf\"")
                    .header("Cache-Control", "no-store")
                    .header("X-Content-Type-Options", "nosniff")
                    .body(admissionService.getDocument(admissionId, type));
        } catch (jakarta.persistence.EntityNotFoundException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping({"/{admissionId}", "/review/{admissionId}"})
    @PreAuthorize(REVIEW_ACCESS)
    public ResponseEntity<?> getAdmissionById(
            @PathVariable("admissionId") Long admissionId) {

        try {
            return ResponseEntity.ok(
                    admissionService.getAdmissionById(admissionId)
            );

        } catch (RuntimeException e) {

            log.warn(
                    "Unable to retrieve admission {}",
                    admissionId,
                    e
            );

            return ResponseEntity.notFound().build();
        }
    }

    // =====================================================
    // 12. GET ADMISSION BY EMAIL
    // =====================================================

    @GetMapping("/email/{email}")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<?> getAdmissionByEmail(
            @PathVariable("email") String email) {

        if (email == null || email.isBlank()) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    "Email address is required"
            );
        }

        try {
            return ResponseEntity.ok(
                    admissionService.getAdmissionByEmail(
                            email.trim().toLowerCase(
                                    java.util.Locale.ROOT
                            )
                    )
            );

        } catch (RuntimeException e) {

            log.warn("Unable to retrieve admission by email", e);

            return ResponseEntity.notFound().build();
        }
    }

    // =====================================================
    // 13. GET ALL ADMISSIONS
    // =====================================================

    @GetMapping
    @PreAuthorize(REVIEW_ACCESS)
    public ResponseEntity<List<AdmissionResponse>> getAllAdmissions() {

        return ResponseEntity.ok(
                admissionService.getAllAdmissions()
        );
    }

    // =====================================================
    // 14. VALIDATE ADMISSION COMPLETION
    // =====================================================

    @GetMapping("/{admissionId}/validate")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<Boolean> validateAdmissionCompletion(
            @PathVariable("admissionId") Long admissionId) {

        try {
            boolean valid =
                    admissionService.validateAdmissionCompletion(
                            admissionId
                    );

            return ResponseEntity.ok(valid);

        } catch (RuntimeException e) {

            log.warn(
                    "Admission validation failed: {}",
                    admissionId,
                    e
            );

            return ResponseEntity.ok(false);
        }
    }

    // =====================================================
    // COMMON REQUEST EXECUTION
    // =====================================================

    private ResponseEntity<?> execute(
            String operation,
            Supplier<?> action) {

        try {
            return ResponseEntity.ok(action.get());

        } catch (RuntimeException e) {
            return handleException(operation, e);
        }
    }

    // =====================================================
    // CENTRALIZED EXCEPTION HANDLING
    // =====================================================

    private ResponseEntity<?> handleException(
            String operation,
            RuntimeException exception) {

        if (exception instanceof
                org.springframework.security.access.AccessDeniedException) {
            throw exception;
        }

        if (exception instanceof IllegalArgumentException) {

            log.warn(
                    "{} failed due to invalid arguments",
                    operation,
                    exception
            );

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Invalid request. Please check the supplied information."
            );
        }

        if (exception instanceof IllegalStateException) {

            log.warn(
                    "{} failed due to an invalid state",
                    operation,
                    exception
            );

            return error(
                    HttpStatus.CONFLICT,
                    "The operation cannot be completed in the current state."
            );
        }

        if (exception instanceof
                jakarta.persistence.EntityNotFoundException) {

            log.warn(
                    "{} failed because a record was not found",
                    operation,
                    exception
            );

            return error(
                    HttpStatus.NOT_FOUND,
                    "The requested record was not found."
            );
        }

        if (exception instanceof
                org.springframework.dao.DataIntegrityViolationException) {

            log.error(
                    "{} failed due to a database constraint",
                    operation,
                    exception
            );

            return error(
                    HttpStatus.CONFLICT,
                    "The operation conflicts with existing database records."
            );
        }

        log.error(
                "{} failed unexpectedly",
                operation,
                exception
        );

        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Unable to complete the operation. Check the server logs."
        );
    }

    // =====================================================
    // STANDARD ERROR RESPONSE
    // =====================================================

    private ResponseEntity<Map<String, Object>> error(
            HttpStatus status,
            String message) {

        return ResponseEntity
                .status(status)
                .body(Map.of(
                        "success", false,
                        "status", status.value(),
                        "error", status.getReasonPhrase(),
                        "message", message
                ));
    }
}
