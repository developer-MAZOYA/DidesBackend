package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.dto.*;
import org.dides.studentmanagement.model.*;
import org.dides.studentmanagement.service.AdmissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admissions")
public class AdmissionController {

    @Autowired
    private AdmissionService admissionService;

    // 1. Start admission process — anonymous applicants may start
    @PostMapping("/Start")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_CREATE')")
    public ResponseEntity<?> createAdmission(@RequestBody CreateAdmissionRequest request) {
        try {
            AdmissionResponse response = admissionService.createAdmission(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 2. Step 1: Personal Information
    @PutMapping("/{admissionId}/personal-info")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updatePersonalInfo(@PathVariable Long admissionId,
                                                @RequestBody AdmissionPersonInfo personalInfo) {
        try {
            return ResponseEntity.ok(admissionService.updatePersonalInfo(admissionId, personalInfo));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 3. Step 2: Next of Kin
    @PutMapping("/{admissionId}/next-of-kin")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateNextOfKin(@PathVariable Long admissionId,
                                             @RequestBody AdmissionNextOfKin nextOfKin) {
        try {
            return ResponseEntity.ok(admissionService.updateNextOfKin(admissionId, nextOfKin));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 4. Step 3: Education Background
    @PutMapping("/{admissionId}/education")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateEducationBackgrounds(@PathVariable Long admissionId,
                                                        @RequestBody List<AdmissionEdu> educationBackgrounds) {
        try {
            return ResponseEntity.ok(
                    admissionService.updateEducationBackgrounds(admissionId, educationBackgrounds));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 5. Step 4: Sponsor Information — now takes { hasSponsor, sponsor }
    @PutMapping("/{admissionId}/sponsor")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateSponsor(@PathVariable Long admissionId,
                                           @RequestBody SponsorStepRequest request) {
        try {
            return ResponseEntity.ok(
                    admissionService.updateSponsor(
                            admissionId, request.getSponsor(), request.isHasSponsor()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 6. Step 5: Course Selection
    @PutMapping("/{admissionId}/courses")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> updateCourseSelection(@PathVariable Long admissionId,
                                                   @RequestBody CourseSelectionRequest request) {
        try {
            return ResponseEntity.ok(
                    admissionService.updateCourseSelection(admissionId, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 7. Final submission — now takes { agreeTermsOfDides }
    @PostMapping("/{admissionId}/submit")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_UPDATE')")
    public ResponseEntity<?> submitAdmission(@PathVariable Long admissionId,
                                             @RequestBody SubmitAdmissionRequest request) {
        try {
            return ResponseEntity.ok(
                    admissionService.submitAdmission(admissionId, request.isAgreeTermsOfDides()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 8. Staff decision: approve — requires ADMISSION_APPROVE (DIRECTOR / ADMIN)
    @PutMapping("/{admissionId}/approve")
    @PreAuthorize("hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> approve(@PathVariable Long admissionId,
                                     @RequestBody(required = false) DecisionRequest request,
                                     Principal principal) {
        try {
            String reason = request != null ? request.getReason() : null;
            return ResponseEntity.ok(
                    admissionService.approveAdmission(admissionId, principal.getName(), reason));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 9. Staff decision: reject — reason required
    @PutMapping("/{admissionId}/reject")
    @PreAuthorize("hasAuthority('ADMISSION_APPROVE')")
    public ResponseEntity<?> reject(@PathVariable Long admissionId,
                                    @RequestBody DecisionRequest request,
                                    Principal principal) {
        try {
            return ResponseEntity.ok(
                    admissionService.rejectAdmission(
                            admissionId, principal.getName(), request.getReason()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 10. Applicant confirms approval using the code — anonymous allowed
    @PostMapping("/{admissionId}/confirm")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<?> confirm(@PathVariable Long admissionId,
                                     @RequestBody ConfirmAdmissionRequest request) {
        try {
            return ResponseEntity.ok(
                    admissionService.confirmAdmission(admissionId, request.getConfirmationCode()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ---------------- READ ENDPOINTS ----------------

    @GetMapping("/{admissionId}")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<?> getAdmissionById(@PathVariable Long admissionId) {
        try {
            return ResponseEntity.ok(admissionService.getAdmissionById(admissionId));
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<?> getAdmissionByEmail(@PathVariable String email) {
        try {
            return ResponseEntity.ok(admissionService.getAdmissionByEmail(email));
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMISSION_READ')")
    public ResponseEntity<List<AdmissionResponse>> getAllAdmissions() {
        return ResponseEntity.ok(admissionService.getAllAdmissions());
    }

    @GetMapping("/{admissionId}/validate")
    @PreAuthorize("isAnonymous() or hasAuthority('ADMISSION_READ')")
    public ResponseEntity<Boolean> validateAdmissionCompletion(@PathVariable Long admissionId) {
        try {
            return ResponseEntity.ok(admissionService.validateAdmissionCompletion(admissionId));
        } catch (RuntimeException e) {
            return ResponseEntity.ok(false);
        }
    }
}
