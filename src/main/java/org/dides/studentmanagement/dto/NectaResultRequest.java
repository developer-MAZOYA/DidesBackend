package org.dides.studentmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.dides.studentmanagement.enums.ExaminationType;

public record NectaResultRequest(

        @NotNull
        ExaminationType examinationType,

        @NotBlank
        @Size(max = 40)
        String examinationNumber,

        @NotNull
        @Min(1980)
        Integer examinationYear

) {}
