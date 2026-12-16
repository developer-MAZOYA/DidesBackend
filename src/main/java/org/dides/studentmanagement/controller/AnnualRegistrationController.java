package org.dides.studentmanagement.controller;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.service.AnnualRegistrationService;
import org.dides.studentmanagement.service.AnnualRegistrationService.Status;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/registration")
@RequiredArgsConstructor
public class AnnualRegistrationController {
    private final AnnualRegistrationService registration;

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public Status mine(Principal principal) {
        return registration.mine(principal.getName());
    }

    @PutMapping(path = "/me/photo", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('STUDENT')")
    public Status uploadPhoto(@RequestParam("photo") org.springframework.web.multipart.MultipartFile photo,
                              Principal principal) {
        return registration.uploadPhoto(principal.getName(), photo);
    }

    @GetMapping("/me/photo")
    @PreAuthorize("hasRole('STUDENT')")
    public org.springframework.http.ResponseEntity<byte[]> photo(Principal principal) {
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.IMAGE_JPEG)
                .header("Cache-Control", "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(registration.myPhoto(principal.getName()));
    }

    @PostMapping("/me/complete")
    @PreAuthorize("hasRole('STUDENT')")
    public Status complete(Principal principal) {
        return registration.complete(principal.getName());
    }

    @GetMapping("/certificates")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public List<java.util.Map<String, Object>> certificates() {
        return registration.certificateQueue();
    }

    @PutMapping("/certificates/{studentId}")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public void verifyCertificates(@PathVariable Long studentId, Principal principal) {
        registration.verifyCertificates(studentId, principal.getName());
    }

    @GetMapping("/finance")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public List<Status> financeQueue() {
        return registration.queue();
    }

    @PutMapping("/finance/{studentId}")
    @PreAuthorize("hasAuthority('FINANCE_CLEAR')")
    public Status recordFinance(@PathVariable Long studentId, @RequestBody FinanceInput input, Principal principal) {
        return registration.recordFinance(studentId, input.amountDue(), input.registrationFee(), input.tuitionFee(), input.amountPaid(), input.reference(), principal.getName());
    }

    @PostMapping("/finance/{studentId}/charges")
    @PreAuthorize("hasAuthority('FINANCE_CLEAR')")
    public Status addCharge(@PathVariable Long studentId, @RequestBody ChargeInput input, Principal principal) {
        return registration.addCharge(studentId, input.kind(), input.description(), input.amount(), principal.getName());
    }

    @PutMapping("/finance/{studentId}/charges/{chargeId}/void")
    @PreAuthorize("hasAuthority('FINANCE_CLEAR')")
    public Status voidCharge(@PathVariable Long studentId, @PathVariable Long chargeId,
                             @RequestBody VoidInput input, Principal principal) {
        return registration.voidCharge(studentId, chargeId, input.reason(), principal.getName());
    }

    public record VoidInput(String reason) {}

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<java.util.Map<String, String>> registrationError(
            org.springframework.web.server.ResponseStatusException error) {
        return org.springframework.http.ResponseEntity.status(error.getStatusCode())
                .body(java.util.Map.of("message", java.util.Objects.toString(error.getReason(), "Registration request failed")));
    }

    public record ChargeInput(String kind, String description, BigDecimal amount) {}

    public record FinanceInput(BigDecimal amountDue, BigDecimal amountPaid, String reference, BigDecimal registrationFee, BigDecimal tuitionFee) {}
}
