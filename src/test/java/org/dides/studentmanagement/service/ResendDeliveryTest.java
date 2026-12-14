package org.dides.studentmanagement.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ResendDeliveryTest {
    @Test
    void sendsAdmissionHtmlOverHttps() {
        var testBuilder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(testBuilder).build();
        var builder = mock(RestClient.Builder.class);
        when(builder.requestFactory(any())).thenReturn(builder);
        when(builder.build()).thenReturn(testBuilder.build());

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer example-key"))
                .andExpect(content().json("""
                        {"from":"Admissions <office@example.test>", "to":["student@example.test"],
                         "subject":"Admission approved", "html":"<p>Confirm your offer</p>"}
                        """))
                .andRespond(withSuccess());

        new ResendDelivery(builder, "example-key")
                .send("office@example.test", "Admissions", "student@example.test",
                        "Admission approved", "<p>Confirm your offer</p>");
        server.verify();
    }
}
