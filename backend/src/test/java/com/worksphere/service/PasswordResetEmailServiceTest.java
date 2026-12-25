package com.worksphere.service;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetEmailServiceTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return provider;
    }

    @Test
    void buildsResetLinkStrictlyFromConfiguredFrontendUrl() {
        PasswordResetEmailService service = new PasswordResetEmailService(
                providerOf(null), "", "", "https://worksphere-frontend-974.pages.dev/"
        );

        String link = service.buildResetLink("abc_123-token");
        assertThat(link).isEqualTo("https://worksphere-frontend-974.pages.dev/reset-password?token=abc_123-token");
        assertThat(service.isSmtpConfigured()).isFalse();
    }

    @Test
    void rejectsNonHttpsRemoteFrontendUrl() {
        assertThatThrownBy(() -> new PasswordResetEmailService(
                providerOf(null), "", "", "http://evil.example.com"
        )).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsLocalhostHttpFrontendUrlForDev() {
        PasswordResetEmailService service = new PasswordResetEmailService(
                providerOf(null), "", "", "http://localhost:5173"
        );
        assertThat(service.buildResetLink("tok"))
                .isEqualTo("http://localhost:5173/reset-password?token=tok");
    }

    @Test
    void skipsSendingSafelyWhenSmtpNotConfigured() {
        JavaMailSender sender = mock(JavaMailSender.class);
        PasswordResetEmailService service = new PasswordResetEmailService(
                providerOf(sender), "", "", "https://worksphere-frontend-974.pages.dev"
        );

        assertThatCode(() -> service.sendPasswordResetEmail("user@example.com", "Test", "tok123", 15))
                .doesNotThrowAnyException();
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendsBrandedEmailWhenSmtpConfigured() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);

        PasswordResetEmailService service = new PasswordResetEmailService(
                providerOf(sender), "smtp.example.com", "no-reply@example.com", "https://worksphere-frontend-974.pages.dev"
        );

        service.sendPasswordResetEmail("user@example.com", "Test <User>", "secretToken123", 15);
        verify(sender).send(message);
        assertThat(message.getSubject()).isEqualTo("Reset your WorkSphere password");
    }

    @Test
    void handlesSmtpDeliveryFailureGracefully() {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        doThrow(new MailSendException("SMTP unavailable")).when(sender).send(any(MimeMessage.class));

        PasswordResetEmailService service = new PasswordResetEmailService(
                providerOf(sender), "smtp.example.com", "no-reply@example.com", "https://worksphere-frontend-974.pages.dev"
        );

        assertThatCode(() -> service.sendPasswordResetEmail("user@example.com", "Test User", "tok", 15))
                .doesNotThrowAnyException();
    }
}
