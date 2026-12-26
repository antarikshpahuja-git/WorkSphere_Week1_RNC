package com.worksphere.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PasswordResetEmailServiceTest {

    private static final String BREVO_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String TEST_API_KEY = "xkeysib-unit-test-secret-do-not-log";
    private static final String SENDER_EMAIL = "sender@worksphere.example";
    private static final String SENDER_NAME = "WorkSphere";
    private static final String FRONTEND_URL = "https://worksphere-frontend-974.pages.dev";
    private static final String RAW_TOKEN = "opaqueResetTokenValue_12345";

    private RestClient.Builder restClientBuilder;
    private MockRestServiceServer server;
    private Logger serviceLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        restClientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(restClientBuilder).build();

        serviceLogger = (Logger) LoggerFactory.getLogger(PasswordResetEmailService.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        serviceLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(logAppender);
    }

    private PasswordResetEmailService createService(String apiKey, String senderEmail, String frontendUrl) {
        return new PasswordResetEmailService(
                restClientBuilder.build(),
                BREVO_URL,
                apiKey,
                senderEmail,
                SENDER_NAME,
                frontendUrl
        );
    }

    private String allLoggedText() {
        return logAppender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .reduce("", (a, b) -> a + "\n" + b);
    }

    @Test
    void buildsResetLinkStrictlyFromConfiguredFrontendUrl() {
        PasswordResetEmailService service = createService("", "", FRONTEND_URL + "/");

        assertThat(service.buildResetLink("abc_123-token"))
                .isEqualTo("https://worksphere-frontend-974.pages.dev/reset-password?token=abc_123-token");
        assertThat(service.isEmailConfigured()).isFalse();
    }

    @Test
    void rejectsNonHttpsRemoteUrls() {
        assertThatThrownBy(() -> createService(TEST_API_KEY, SENDER_EMAIL, "http://evil.example.com"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new PasswordResetEmailService(
                restClientBuilder.build(),
                "http://api.brevo.com/v3/smtp/email",
                TEST_API_KEY,
                SENDER_EMAIL,
                SENDER_NAME,
                FRONTEND_URL
        )).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsLocalhostHttpFrontendUrlForDev() {
        PasswordResetEmailService service = createService("", "", "http://localhost:5173");
        assertThat(service.buildResetLink("tok"))
                .isEqualTo("http://localhost:5173/reset-password?token=tok");
    }

    @Test
    void skipsSendingSafelyWhenBrevoConfigIncomplete() {
        PasswordResetEmailService service = createService("", SENDER_EMAIL, FRONTEND_URL);

        Optional<String> messageId = service.sendAndCaptureMessageId("user@example.com", "Test", RAW_TOKEN, 15);
        assertThat(messageId).isEmpty();
        server.verify();

        String logs = allLoggedText();
        assertThat(logs).contains("incomplete");
        assertThat(logs).doesNotContain(RAW_TOKEN, "user@example.com");
    }

    @Test
    void sendsBrandedBrevoRequestAndCapturesMessageIdWithoutLoggingSecrets() {
        String expectedLink = FRONTEND_URL + "/reset-password?token=" + RAW_TOKEN;
        server.expect(requestTo(BREVO_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", TEST_API_KEY))
                .andExpect(header("Accept", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.sender.name").value(SENDER_NAME))
                .andExpect(jsonPath("$.sender.email").value(SENDER_EMAIL))
                .andExpect(jsonPath("$.to[0].email").value("recipient@example.com"))
                .andExpect(jsonPath("$.subject").value("Reset your WorkSphere password"))
                .andExpect(jsonPath("$.htmlContent", containsString(expectedLink)))
                .andExpect(jsonPath("$.htmlContent", containsString("15")))
                .andExpect(jsonPath("$.htmlContent", containsString("Test &lt;User&gt;")))
                .andExpect(jsonPath("$.htmlContent", not(containsString("Test <User>"))))
                .andExpect(jsonPath("$.textContent", containsString(expectedLink)))
                .andRespond(withSuccess(
                        "{\"messageId\":\"<msg-123@brevo.example>\"}",
                        MediaType.APPLICATION_JSON
                ));

        PasswordResetEmailService service = createService(TEST_API_KEY, SENDER_EMAIL, FRONTEND_URL);
        Optional<String> messageId = service.sendAndCaptureMessageId(
                "recipient@example.com", "Test <User>", RAW_TOKEN, 15
        );

        server.verify();
        assertThat(messageId).contains("<msg-123@brevo.example>");

        String logs = allLoggedText();
        assertThat(logs).contains("<msg-123@brevo.example>");
        assertThat(logs).doesNotContain(TEST_API_KEY, RAW_TOKEN, "recipient@example.com");
    }

    @Test
    void handlesBrevoAuthenticationFailureWithoutLeakingSecretsOrBody() {
        server.expect(requestTo(BREVO_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"Invalid key " + TEST_API_KEY + "\"}"));

        PasswordResetEmailService service = createService(TEST_API_KEY, SENDER_EMAIL, FRONTEND_URL);
        Optional<String> messageId = service.sendAndCaptureMessageId(
                "recipient@example.com", "Test User", RAW_TOKEN, 15
        );

        server.verify();
        assertThat(messageId).isEmpty();

        String logs = allLoggedText();
        assertThat(logs).contains("authentication rejected").contains("401");
        assertThat(logs).doesNotContain(TEST_API_KEY, RAW_TOKEN, "recipient@example.com", "Invalid key");
    }

    @Test
    void handlesBrevoRateLimit429Safely() {
        server.expect(requestTo(BREVO_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"rate limit exceeded\"}"));

        PasswordResetEmailService service = createService(TEST_API_KEY, SENDER_EMAIL, FRONTEND_URL);
        Optional<String> messageId = service.sendAndCaptureMessageId(
                "recipient@example.com", "Test User", RAW_TOKEN, 15
        );

        server.verify();
        assertThat(messageId).isEmpty();

        String logs = allLoggedText();
        assertThat(logs).contains("429");
        assertThat(logs).doesNotContain(TEST_API_KEY, RAW_TOKEN, "recipient@example.com", "rate limit exceeded");
    }

    @Test
    void handlesBrevoServerError5xxSafely() {
        server.expect(requestTo(BREVO_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"upstream internal secret error\"}"));

        PasswordResetEmailService service = createService(TEST_API_KEY, SENDER_EMAIL, FRONTEND_URL);
        Optional<String> messageId = service.sendAndCaptureMessageId(
                "recipient@example.com", "Test User", RAW_TOKEN, 15
        );

        server.verify();
        assertThat(messageId).isEmpty();

        String logs = allLoggedText();
        assertThat(logs).contains("500");
        assertThat(logs).doesNotContain(TEST_API_KEY, RAW_TOKEN, "recipient@example.com", "upstream internal secret error");
    }

    @Test
    void handlesConnectionTimeoutGracefullyWithoutLeakingSecrets() {
        server.expect(requestTo(BREVO_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("connect timed out"));
                });

        PasswordResetEmailService service = createService(TEST_API_KEY, SENDER_EMAIL, FRONTEND_URL);
        assertThatCode(() -> {
            Optional<String> messageId = service.sendAndCaptureMessageId(
                    "recipient@example.com", "Test User", RAW_TOKEN, 15
            );
            assertThat(messageId).isEmpty();
        }).doesNotThrowAnyException();

        server.verify();
        String logs = allLoggedText();
        assertThat(logs).contains("network/timeout").contains("SocketTimeoutException");
        assertThat(logs).doesNotContain(TEST_API_KEY, RAW_TOKEN, "recipient@example.com");
    }
}
