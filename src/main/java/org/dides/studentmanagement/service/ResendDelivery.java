package org.dides.studentmanagement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
class ResendDelivery {
    private final RestClient http;
    private final String apiKey;

    ResendDelivery(RestClient.Builder builder, @Value("${RESEND_API_KEY:}") String apiKey) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.requestFactory(factory).build();
        this.apiKey = apiKey;
    }

    void send(String from, String senderName, String to, String subject, String html) {
        if (apiKey.isBlank() || from.isBlank()) {
            throw new MailSendException("Resend API key or sender address is missing");
        }

        String sender = senderName.isBlank() ? from : senderName + " <" + from + ">";
        try {
            http.post().uri("https://api.resend.com/emails")
                    .headers(headers -> headers.setBearerAuth(apiKey))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("from", sender, "to", List.of(to), "subject", subject, "html", html))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new MailSendException("Resend returned HTTP " + ex.getStatusCode().value() + " for mail delivery");
        }
    }
}
