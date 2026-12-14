package org.dides.studentmanagement.service;

import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;

public interface NectaService {

    NectaResultResponse retrieveResults(
            NectaResultRequest request
    );
}
