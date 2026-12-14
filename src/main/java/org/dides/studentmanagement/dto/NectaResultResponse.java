package org.dides.studentmanagement.dto;

import org.dides.studentmanagement.enums.ExaminationType;

import java.util.List;

public record NectaResultResponse(

        boolean found,
        boolean verified,
        String verificationStatus,
        String message,

        ExaminationType examinationType,
        String examinationNumber,
        Integer examinationYear,

        String schoolName,
        String division,
        String points,
        String averageGrade,

        List<NectaSubjectResult> subjects,

        String source,
        String sourceUrl

) {}
