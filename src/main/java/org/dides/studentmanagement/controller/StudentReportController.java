package org.dides.studentmanagement.controller;

import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.service.StudentReportService;
import org.dides.studentmanagement.service.StudentReportService.AcademicDocument;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/student-reports")
@RequiredArgsConstructor
public class StudentReportController {
    private final StudentReportService reports;

    @GetMapping("/{studentId}/statement")
    @PreAuthorize("hasAuthority('FINANCE_CLEAR')")
    public ResponseEntity<byte[]> statement(@PathVariable Long studentId, @RequestParam int year) {
        return download(reports.statement(studentId, year), "DIDES-financial-statement-" + year + ".pdf");
    }

    @GetMapping("/{studentId}/academic")
    @PreAuthorize("hasAuthority('ACADEMIC_MANAGE')")
    public ResponseEntity<byte[]> academic(@PathVariable Long studentId, @RequestParam AcademicDocument type,
                                           @RequestParam(required = false) Integer year,
                                           @RequestParam(required = false) Integer semester) {
        return download(reports.academic(studentId, type, year, semester),
                "DIDES-" + type.name().toLowerCase(java.util.Locale.ROOT) + "-" + studentId + ".pdf");
    }

    private ResponseEntity<byte[]> download(byte[] content, String filename) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(content);
    }
}
