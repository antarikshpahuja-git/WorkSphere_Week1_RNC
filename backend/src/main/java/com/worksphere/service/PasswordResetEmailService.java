package com.worksphere.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Sends branded WorkSphere password-reset emails via configurable SMTP.
 *
 * Security notes:
 * - Constructs reset links strictly from APP_PUBLIC_FRONTEND_URL (never from incoming Host headers).
 * - Never logs recipient email addresses, reset tokens, or SMTP credentials.
 * - Fails gracefully when SMTP is not configured so application startup and API responses remain safe.
 */
@Service
@Profile("!test")
public class PasswordResetEmailService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailFrom;
    private final String publicFrontendUrl;

    @Autowired
    public PasswordResetEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${app.mail.from:}") String mailFrom,
            @Value("${app.public-frontend-url:http://localhost:5173}") String publicFrontendUrl
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost == null ? "" : mailHost.trim();
        this.mailFrom = mailFrom == null ? "" : mailFrom.trim();
        this.publicFrontendUrl = validateFrontendUrl(publicFrontendUrl);
    }

    public boolean isSmtpConfigured() {
        return !mailHost.isEmpty() && !mailFrom.isEmpty() && mailSenderProvider.getIfAvailable() != null;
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
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || mailHost.isEmpty() || mailFrom.isEmpty()) {
            log.warn("Password reset email was not sent because SMTP configuration (MAIL_HOST, MAIL_FROM) is incomplete.");
            return;
        }

        String resetLink = buildResetLink(rawToken);
        String greetingName = (recipientName == null || recipientName.isBlank()) ? "there" : recipientName.trim();
        String plainText = buildPlainTextBody(greetingName, resetLink, expiryMinutes);
        String htmlBody = buildHtmlBody(greetingName, resetLink, expiryMinutes);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(recipientEmail);
            helper.setSubject("Reset your WorkSphere password");
            helper.setText(plainText, htmlBody);
            mailSender.send(message);
            log.info("Password reset email dispatched via SMTP.");
        } catch (MessagingException | MailException ex) {
            // Do not log recipient email, reset token, or raw SMTP auth details
            log.warn("Failed to deliver password reset email via SMTP ({}).", ex.getClass().getSimpleName());
        }
    }

    private static String validateFrontendUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalStateException("APP_PUBLIC_FRONTEND_URL must not be blank.");
        }
        String normalized = rawUrl.trim().replaceAll("/+$", "");
        URI uri;
        try {
            uri = URI.create(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("APP_PUBLIC_FRONTEND_URL is not a valid URL.", ex);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        boolean isLocalHttp = "http".equals(scheme) && ("localhost".equals(host) || "127.0.0.1".equals(host));

        if (!"https".equals(scheme) && !isLocalHttp) {
            throw new IllegalStateException("APP_PUBLIC_FRONTEND_URL must use https:// (or http://localhost for local development).");
        }
        if (host.isEmpty() || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalStateException("APP_PUBLIC_FRONTEND_URL must be a clean base URL without credentials, query, or fragment.");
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
}
