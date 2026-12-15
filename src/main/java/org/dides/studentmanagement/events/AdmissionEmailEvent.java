package org.dides.studentmanagement.events;

public record AdmissionEmailEvent(
        Type type,
        String email,
        String studentName,
        String applicationNumber,
        String confirmationCode,
        String reason,
        String registrationNumber,
        String mobileNumber
) {
    public enum Type {
        APPROVED,
        REJECTED,
        CONFIRMED
    }
}
