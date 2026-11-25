package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.model.StudentProfile;
import org.dides.studentmanagement.repo.StudentProfileRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/student-profiles")
public class StudentProfileController {

    @Autowired private StudentProfileRepo studentRepo;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<List<StudentProfile>> getAll() {
        return ResponseEntity.ok(studentRepo.findAll());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('USER_CREATE')")
    public ResponseEntity<?> create(@RequestBody StudentProfile profile) {
        try {
            profile.setEnrolledAt(LocalDate.now());
            return ResponseEntity.ok(studentRepo.save(profile));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
