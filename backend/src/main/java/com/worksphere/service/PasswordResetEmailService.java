package com.worksphere.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Sends branded WorkSphere password-reset emails via Brevo's HTTPS transactional email API
 * (POST https://api.brevo.com/v3/smtp/email).
 *
 * Security notes:
 * - Uses HTTPS instead of outbound SMTP ports (which are blocked on Render Free).
 * - Constructs reset links strictly from APP_PUBLIC_FRONTEND_URL (never from incoming Host headers).
 * - Never logs API keys, recipient email addresses, reset tokens, or raw error response bodies.
 * - Fails gracefully when Brevo is unconfigured or returns errors so API responses stay generic.
 */
@Service
@Profile("!test")
public class PasswordResetEmailService {

    public static final String DEFAULT_BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String BREVO_API_KEY_HEADER = "api-key";
    private static final Duration HTTP_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration HTTP_READ_TIMEOUT = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailService.class);

    private final RestClient restClient;
    private final String brevoApiUrl;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;
    private final String publicFrontendUrl;

    @Autowired
    public PasswordResetEmailService(
            @Value("${app.mail.brevo.api-url:" + DEFAULT_BREVO_API_URL + "}") String brevoApiUrl,
            @Value("${app.mail.brevo.api-key:}") String apiKey,
            @Value("${app.mail.brevo.sender-email:}") String senderEmail,
            @Value("${app.mail.brevo.sender-name:WorkSphere}") String senderName,
            @Value("${app.public-frontend-url:http://localhost:5173}") String publicFrontendUrl
    ) {
        this(
                buildDefaultRestClient(),
                brevoApiUrl,
                apiKey,
                senderEmail,
                senderName,
                publicFrontendUrl
        );
    }

    PasswordResetEmailService(
            RestClient restClient,
            String brevoApiUrl,
            String apiKey,
            String senderEmail,
            String senderName,
            String publicFrontendUrl
    ) {
        this.restClient = restClient;
        this.brevoApiUrl = validateHttpsUrl(brevoApiUrl, "BREVO_API_URL");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.senderEmail = senderEmail == null ? "" : senderEmail.trim();
        String trimmedSenderName = senderName == null ? "" : senderName.trim();
        this.senderName = trimmedSenderName.isEmpty() ? "WorkSphere" : trimmedSenderName;
        this.publicFrontendUrl = validateHttpsUrl(publicFrontendUrl, "APP_PUBLIC_FRONTEND_URL");
    }

    private static RestClient buildDefaultRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(HTTP_CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(HTTP_READ_TIMEOUT);
        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    public boolean isEmailConfigured() {
        return !apiKey.isEmpty() && !senderEmail.isEmpty() && !senderName.isEmpty();
    }

    public String buildResetLink(String rawToken) {
        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        return publicFrontendUrl + "/reset-password?token=" + encodedToken;
    }

    public void sendPasswordResetEmail(
            String recipientEmail,
            String recipientName,
            String rawToken,
            long expiryMinutes
    ) {
        sendAndCaptureMessageId(recipientEmail, recipientName, rawToken, expiryMinutes);
    }

    Optional<String> sendAndCaptureMessageId(
            String recipientEmail,
            String recipientName,
            String rawToken,
            long expiryMinutes
    ) {
        if (!isEmailConfigured()) {
            log.warn("Password reset email was not sent because Brevo configuration (BREVO_API_KEY, BREVO_SENDER_EMAIL) is incomplete.");
            return Optional.empty();
        }

        String resetLink = buildResetLink(rawToken);
        String greetingName = (recipientName == null || recipientName.isBlank()) ? "there" : recipientName.trim();
        String plainText = buildPlainTextBody(greetingName, resetLink, expiryMinutes);
        String htmlBody = buildHtmlBody(greetingName, resetLink, expiryMinutes);

        BrevoEmailRequest payload = new BrevoEmailRequest(
                new BrevoSender(senderName, senderEmail),
                List.of(new BrevoRecipient(recipientEmail, greetingName)),
                "Reset your WorkSphere password",
                htmlBody,
                plainText
        );

        try {
            BrevoEmailResponse response = restClient.post()
                    .uri(brevoApiUrl)
                    .header(BREVO_API_KEY_HEADER, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(BrevoEmailResponse.class);

            String messageId = (response != null && response.messageId() != null && !response.messageId().isBlank())
                    ? response.messageId().trim()
                    : null;

            if (messageId != null) {
                log.info("Password reset email dispatched via Brevo (messageId={}).", messageId);
                return Optional.of(messageId);
            }
            log.info("Password reset email dispatched via Brevo.");
            return Optional.empty();
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            // Never log response body, API key, recipient email, or reset token
            if (status == 401 || status == 403) {
                log.warn("Brevo email delivery failed: authentication rejected (HTTP {}). Verify BREVO_API_KEY.", status);
            } else if (status == 429) {
                log.warn("Brevo email delivery rate-limited (HTTP 429).");
            } else if (status >= 500) {
                log.warn("Brevo email service error (HTTP {}).", status);
            } else {
                log.warn("Brevo email request rejected (HTTP {}).", status);
            }
            return Optional.empty();
        } catch (ResourceAccessException ex) {
            String causeType = ex.getCause() != null ? ex.getCause().getClass().getSimpleName() : ex.getClass().getSimpleName();
            log.warn("Brevo email delivery failed due to network/timeout error ({}).", causeType);
            return Optional.empty();
        } catch (RestClientException ex) {
            log.warn("Brevo email delivery failed unexpectedly ({}).", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static String validateHttpsUrl(String rawUrl, String envName) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalStateException(envName + " must not be blank.");
        }
        String normalized = rawUrl.trim().replaceAll("/+$", "");
        URI uri;
        try {
            uri = URI.create(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(envName + " is not a valid URL.", ex);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        boolean isLocalHttp = "http".equals(scheme) && ("localhost".equals(host) || "127.0.0.1".equals(host));

        if (!"https".equals(scheme) && !isLocalHttp) {
            throw new IllegalStateException(envName + " must use https:// (or http://localhost for local development).");
        }
        if (host.isEmpty() || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalStateException(envName + " must be a clean URL without credentials, query, or fragment.");
        }
        return normalized;
    }

    private static String buildPlainTextBody(String name, String resetLink, long expiryMinutes) {
        return """
                WorkSphere — Password Reset

                Hi %s,

                We received a request to reset the password for your WorkSphere account.

                Reset your password using the link below:
                %s

                This link will expire in %d minutes and can only be used once.

                If you did not request a password reset, you can safely ignore this email. Your current password will remain unchanged.

                — WorkSphere Team
                """.formatted(name, resetLink, expiryMinutes);
    }

    private static String buildHtmlBody(String name, String resetLink, long expiryMinutes) {
        String safeName = escapeHtml(name);
        String safeLink = escapeHtml(resetLink);
        return """
                <!doctype html>
                <html lang="en">
                  <body style="margin:0;padding:24px;background-color:#f8fafc;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#0f172a;">
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;">
                      <tr>
                        <td style="background:#312e81;padding:20px 28px;color:#ffffff;">
                          <div style="font-size:18px;font-weight:700;letter-spacing:-0.01em;">WorkSphere</div>
                          <div style="font-size:12px;color:#c7d2fe;margin-top:2px;">Project &amp; Team Management Platform</div>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:28px;">
                          <h1 style="margin:0 0 12px;font-size:20px;font-weight:700;color:#0f172a;">Reset your password</h1>
                          <p style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#334155;">Hi %s,</p>
                          <p style="margin:0 0 20px;font-size:14px;line-height:1.6;color:#334155;">
                            We received a request to reset the password for your WorkSphere account. Click the button below to choose a new password.
                          </p>
                          <p style="margin:0 0 22px;">
                            <a href="%s" style="display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;font-size:14px;font-weight:600;padding:12px 20px;border-radius:8px;">
                              Reset Password
                            </a>
                          </p>
                          <p style="margin:0 0 14px;font-size:13px;line-height:1.6;color:#475569;">
                            This link expires after <strong>%d minutes</strong> and can only be used once.
                          </p>
                          <p style="margin:0 0 18px;font-size:12px;line-height:1.6;color:#64748b;word-break:break-all;">
                            If the button does not work, copy and paste this link into your browser:<br />
                            <a href="%s" style="color:#4f46e5;">%s</a>
                          </p>
                          <div style="border-top:1px solid #e2e8f0;padding-top:16px;font-size:12px;line-height:1.6;color:#64748b;">
                            If you did not request a password reset, you can safely ignore this email. Your current password will remain unchanged.
                          </div>
                        </td>
                      </tr>
                    </table>
                  </body>
                </html>
                """.formatted(safeName, safeLink, expiryMinutes, safeLink, safeLink);
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    record BrevoSender(String name, String email) {
    }

    record BrevoRecipient(String email, String name) {
    }

    record BrevoEmailRequest(
            BrevoSender sender,
            List<BrevoRecipient> to,
            String subject,
            String htmlContent,
            String textContent
    ) {
    }

    record BrevoEmailResponse(String messageId) {
    }
}
