
package org.dides.studentmanagement.service;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.events.AdmissionEmailEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
public class AdmissionEmailService {

    private final JavaMailSender mailSender;
    private final ResendDelivery resend;

    @Value("${DIDES_MAIL_TRANSPORT:smtp}")
    private String mailTransport;

    @Value("${app.mail.from}")
    private String fromEmail;

    @Value("${app.mail.sender-name}")
    private String senderName;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    public void send(AdmissionEmailEvent event) throws Exception {

        switch (event.type()) {
            case APPROVED -> sendApprovalEmail(event);
            case REJECTED -> sendRejectionEmail(event);
            case CONFIRMED -> sendConfirmationEmail(event);
        }
    }

    // ==========================================
    // APPROVAL EMAIL
    // ==========================================

    private void sendApprovalEmail(
            AdmissionEmailEvent event) throws Exception {

        String content = """
            <p>Dear <strong>%s</strong>,</p>

            <p>Congratulations! Your application to Dodoma
            Institute of Development and Entrepreneurship
            Studies (DIDES) has been approved.</p>

            <div class="details">
                <p>Application Number</p>
                <strong>%s</strong>

                <p>Admission Status</p>
                <strong style="color:#15803d;">APPROVED</strong>

                <p>Your Confirmation Code</p>
                <div class="code">%s</div>
            </div>

            <p>Please visit the admission portal and enter
            the confirmation code above to confirm your admission.</p>

            <p>Keep your confirmation code private.</p>

            <a class="button" href="%s">
                Confirm My Admission
            </a>

            <p>After confirming, sign in to complete student registration.
            Your permanent registration number is issued once registration is complete.</p>
            """.formatted(
                escape(event.studentName()),
                escape(event.applicationNumber()),
                escape(event.confirmationCode()),
                escape(frontendUrl.replaceFirst("/+$", "") + "/portal/status")
        );

        sendHtmlEmail(
                event.email(),
                "Congratulations! Your DIDES Admission Is Approved",
                buildTemplate("Admission Approved", content)
        );
    }

    // ==========================================
    // REJECTION EMAIL
    // ==========================================

    private void sendRejectionEmail(
            AdmissionEmailEvent event) throws Exception {

        String content = """
            <p>Dear <strong>%s</strong>,</p>

            <p>Thank you for your interest in studying at DIDES.</p>

            <p>Following a review of your application,
            we regret to inform you that your application
            has not been approved.</p>

            <div class="details">
                <p>Application Number</p>
                <strong>%s</strong>

                <p>Admission Status</p>
                <strong style="color:#dc2626;">REJECTED</strong>

                <p>Reason for Rejection</p>
                <strong>%s</strong>
            </div>

            <p>Please contact our Admission Office
            for further information or assistance.</p>

            <a class="button" href="%s">
                Visit DIDES Portal
            </a>
            """.formatted(
                escape(event.studentName()),
                escape(event.applicationNumber()),
                escape(event.reason()),
                escape(frontendUrl)
        );

        sendHtmlEmail(
                event.email(),
                "DIDES Admission Application Decision",
                buildTemplate("Admission Decision", content)
        );
    }

    // ==========================================
    // CONFIRMATION EMAIL
    // ==========================================

    private void sendConfirmationEmail(
            AdmissionEmailEvent event) throws Exception {

        String content = """
            <p>Dear <strong>%s</strong>,</p>

            <p>Congratulations! You have successfully
            confirmed your admission to DIDES.</p>

            <div class="details">
                <p>Application Number</p>
                <strong>%s</strong>

                <p>Admission Status</p>
                <strong style="color:#15803d;">CONFIRMED</strong>

            </div>

            <p>Sign in to the student portal and complete annual registration after
            the college records your finance clearance. Your permanent student
            registration number will appear after completion.</p>

            <a class="button" href="%s">
                Visit Student Portal
            </a>

            <p>Welcome to the DIDES community.</p>
            """.formatted(
                escape(event.studentName()),
                escape(event.applicationNumber()),
                escape(frontendUrl)
        );

        sendHtmlEmail(
                event.email(),
                "Welcome to DIDES - Complete Student Registration",
                buildTemplate("Welcome to DIDES", content)
        );
    }

    // ==========================================
    // COMMON HTML TEMPLATE
    // ==========================================

    private String buildTemplate(
            String title,
            String content) {

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport"
                      content="width=device-width, initial-scale=1">
                <style>
                    body {
                        margin: 0;
                        padding: 24px;
                        background: #f4f5f9;
                        font-family: Arial, sans-serif;
                        color: #263247;
                        line-height: 1.7;
                    }

                    .container {
                        max-width: 600px;
                        margin: auto;
                        background: #ffffff;
                        border-radius: 14px;
                        overflow: hidden;
                    }

                    .header {
                        background: #30205f;
                        color: #ffffff;
                        text-align: center;
                        padding: 32px 20px;
                    }

                    .header h1 {
                        margin: 0;
                        font-size: 32px;
                        letter-spacing: 3px;
                    }

                    .header p {
                        margin: 8px 0 0;
                        font-size: 12px;
                    }

                    .content {
                        padding: 30px;
                    }

                    .content h2 {
                        color: #30205f;
                    }

                    .details {
                        background: #f5f3ff;
                        border: 1px solid #ddd6fe;
                        border-radius: 10px;
                        padding: 20px;
                        margin: 24px 0;
                    }

                    .details p {
                        margin: 12px 0 3px;
                        color: #64748b;
                        font-size: 13px;
                    }

                    .code {
                        background: #ffffff;
                        border: 2px dashed #6d28d9;
                        color: #30205f;
                        padding: 18px 8px;
                        margin-top: 12px;
                        text-align: center;
                        font-size: 24px;
                        font-weight: bold;
                        letter-spacing: 2px;
                    }

                    .button {
                        display: inline-block;
                        background: #30205f;
                        color: #ffffff !important;
                        text-decoration: none;
                        padding: 14px 25px;
                        border-radius: 8px;
                        font-weight: bold;
                        margin: 12px 0;
                    }

                    .footer {
                        background: #f1f5f9;
                        padding: 22px;
                        text-align: center;
                        font-size: 12px;
                        color: #64748b;
                    }
                </style>
            </head>
            <body>
                <div class="container">
                    <div class="header">
                        <h1>DIDES</h1>
                        <p>Dodoma Institute of Development
                        and Entrepreneurship Studies</p>
                    </div>

                    <div class="content">
                        <h2>%s</h2>

                        %s

                        <p>Kind regards,<br>
                        <strong>DIDES Admission Office</strong></p>
                    </div>

                    <div class="footer">
                        Dodoma, Tanzania<br>
                        This is an automated system notification.
                    </div>
                </div>
            </body>
            </html>
            """.formatted(title, content);
    }

    private void sendHtmlEmail(
            String recipient,
            String subject,
            String html) throws Exception {

        if ("resend".equals(mailTransport)) {
            resend.send(fromEmail, senderName, recipient, subject, html);
            return;
        }
        if (!"smtp".equals(mailTransport)) {
            throw new IllegalStateException("Unknown DIDES mail transport");
        }

        MimeMessage message = mailSender.createMimeMessage();

        MimeMessageHelper helper =
                new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail, senderName);
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(html, true);

        mailSender.send(message);
    }

    private String escape(String value) {
        return HtmlUtils.htmlEscape(
                value == null ? "" : value
        );
    }
}
