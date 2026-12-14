package org.dides.studentmanagement.controller;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;
import org.dides.studentmanagement.service.NectaService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/necta")
@RequiredArgsConstructor
public class NectaController {

    private final NectaService nectaService;

    @PostMapping("/results")
    public ResponseEntity<?> retrieveResults(
            @Valid @RequestBody NectaResultRequest request) {

        try {

            NectaResultResponse response =
                    nectaService.retrieveResults(request);

            if (response.found()) {

                return ResponseEntity.ok(response);
            }

            if ("UNAVAILABLE".equals(
                    response.verificationStatus())) {

                return ResponseEntity
                        .status(503)
                        .body(response);
            }

            return ResponseEntity
                    .status(404)
                    .body(response);

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message", e.getMessage()
                    )
            );
        }
    }
}
