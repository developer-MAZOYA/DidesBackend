
package org.dides.studentmanagement.events;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dides.studentmanagement.service.AdmissionEmailService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdmissionEmailListener {

    private final AdmissionEmailService emailService;

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void handleAdmissionEmail(
            AdmissionEmailEvent event) {

        try {

            emailService.send(event);

            log.info(
                    "EMAIL SENT SUCCESSFULLY: type={}, application={}",
                    event.type(),
                    event.applicationNumber()
            );

        } catch (Exception e) {

            log.error(
                    "EMAIL DELIVERY FAILED: type={}, application={}",
                    event.type(),
                    event.applicationNumber(),
                    e
            );
        }
    }
}
