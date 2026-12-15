package org.dides.studentmanagement.service;

import org.dides.studentmanagement.events.AdmissionEmailEvent;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdmissionSmsServiceTest {
    @Test
    void submitsTheSixDigitCodeToBeemWithTheNormalizedApplicantNumber() {
        var builder = RestClient.builder().baseUrl("https://apisms.beem.africa");
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = configuredService(builder.build());
        server.expect(requestTo("https://apisms.beem.africa/v1/send"))
                .andExpect(header("Authorization", "Basic dGVzdC1rZXk6dGVzdC1zZWNyZXQ="))
                .andExpect(jsonPath("$.source_addr").value("DIDES"))
                .andExpect(jsonPath("$.recipients[0].dest_addr").value("255712345678"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("012345")))
                .andRespond(withSuccess("{\"successful\":true,\"valid\":1}", MediaType.APPLICATION_JSON));

        service.send(offer());
        server.verify();
    }

    @Test
    void treatsARejectedRecipientAsFailureEvenWhenHttpSucceeds() {
        var builder = RestClient.builder().baseUrl("https://apisms.beem.africa");
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = configuredService(builder.build());
        server.expect(requestTo("https://apisms.beem.africa/v1/send"))
                .andRespond(withSuccess("{\"successful\":true,\"valid\":0}", MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class, () -> service.send(offer()));
        server.verify();
    }

    private AdmissionSmsService configuredService(RestClient client) {
        var service = new AdmissionSmsService(client);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "key", "test-key");
        ReflectionTestUtils.setField(service, "secret", "test-secret");
        ReflectionTestUtils.setField(service, "senderId", "DIDES");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://dides.example");
        return service;
    }

    private AdmissionEmailEvent offer() {
        return new AdmissionEmailEvent(AdmissionEmailEvent.Type.APPROVED,
                "student@example.test", "Test Student", "APP-1", "012345", null, null, "0712 345 678");
    }
}
