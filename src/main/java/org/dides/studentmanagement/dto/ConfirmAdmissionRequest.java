package org.dides.studentmanagement.dto;

public class ConfirmAdmissionRequest {
    private String confirmationCode;
    private String password;
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmationCode() { return confirmationCode; }
    public void setConfirmationCode(String confirmationCode) { this.confirmationCode = confirmationCode; }
}
