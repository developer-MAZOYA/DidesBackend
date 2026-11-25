// dto/SponsorStepRequest.java
package org.dides.studentmanagement.dto;

import org.dides.studentmanagement.model.AdmissionSponsor;

public class SponsorStepRequest {
    private boolean hasSponsor;
    private AdmissionSponsor sponsor;
    public boolean isHasSponsor() { return hasSponsor; }
    public void setHasSponsor(boolean hasSponsor) { this.hasSponsor = hasSponsor; }
    public AdmissionSponsor getSponsor() { return sponsor; }
    public void setSponsor(AdmissionSponsor sponsor) { this.sponsor = sponsor; }
}
