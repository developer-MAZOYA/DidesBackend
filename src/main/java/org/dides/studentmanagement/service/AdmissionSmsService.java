package org.dides.studentmanagement.service;

import org.dides.studentmanagement.events.AdmissionEmailEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Service
public class AdmissionSmsService {
    private final RestClient client;

    @Value("${DIDES_SMS_ENABLED:false}") private boolean enabled;
    @Value("${BEEM_API_KEY:}") private String key;
    @Value("${BEEM_SECRET_KEY:}") private String secret;
    @Value("${BEEM_SENDER_ID:}") private String senderId;
    @Value("${app.frontend.url}") private String frontendUrl;

    public AdmissionSmsService() {
        this(createClient());
    }

    AdmissionSmsService(RestClient client) {
        this.client = client;
    }

    private static RestClient createClient() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().baseUrl("https://apisms.beem.africa").requestFactory(factory).build();
    }

    public boolean enabled() {
        return enabled;
    }

    public void send(AdmissionEmailEvent offer) {
        if (!enabled || key.isBlank() || secret.isBlank() || senderId.isBlank()) {
            throw new IllegalStateException("SMS service is not configured");
        }
        String message = "DIDES: Your admission is approved. Confirmation code: "
                + offer.confirmationCode() + ". Confirm at " + frontendUrl.replaceFirst("/+$", "") + "/portal/status";
        var payload = Map.of(
                "source_addr", senderId, "encoding", 0, "schedule_time", "", "message", message,
                "recipients", List.of(Map.of("recipient_id", "1", "dest_addr", normalizePhone(offer.mobileNumber())))
        );
        var response = client.post().uri("/v1/send")
                .headers(headers -> headers.setBasicAuth(key, secret))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload).retrieve().body(JsonNode.class);
        if (response == null || !response.path("successful").asBoolean(false)
                || response.path("valid").asInt() != 1) {
            throw new IllegalStateException("Beem did not accept the confirmation SMS");
        }
    }

    static String normalizePhone(String mobileNumber) {
        String phone = mobileNumber == null ? "" : mobileNumber.replaceAll("[\\s().-]", "");
        if (phone.matches("0[67][0-9]{8}")) phone = "+255" + phone.substring(1);
        if (phone.matches("255[67][0-9]{8}")) phone = "+" + phone;
        if (phone.startsWith("00")) phone = "+" + phone.substring(2);
        if (!phone.matches("\\+[1-9][0-9]{7,14}")) {
            throw new IllegalArgumentException("A valid applicant mobile number is required");
        }
        return phone.substring(1);
    }
}
