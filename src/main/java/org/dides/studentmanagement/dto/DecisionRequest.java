package org.dides.studentmanagement.dto;

public class DecisionRequest {
    private String reason;   // required on REJECTED, optional on APPROVED
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
