package io.github.viveksadhu9725.helpdesk.mail;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/**
 * Brevo Transactional Email API (HTTPS) implementation of {@link EmailService}.
 *
 * <p>Used in production environments such as Render where outbound SMTP ports (587/465) are
 * blocked. Never logs recipient emails, OTPs, reset links, or the Brevo API key.
 */
@Service
@ConditionalOnProperty(name = "helpdesk.mail.provider", havingValue = "brevo-api")
public class BrevoApiEmailService implements EmailService {

	static final URI BREVO_EMAIL_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");

	private static final Logger log = LoggerFactory.getLogger(BrevoApiEmailService.class);

	private final HelpdeskMailProperties properties;

	private final ObjectMapper objectMapper;

	private final HttpClient httpClient;

	@Autowired
	public BrevoApiEmailService(HelpdeskMailProperties properties, ObjectMapper objectMapper) {
		this(properties, objectMapper,
				HttpClient.newBuilder().connectTimeout(Duration.ofMillis(properties.timeoutMs())).build());
	}

	BrevoApiEmailService(HelpdeskMailProperties properties, ObjectMapper objectMapper, HttpClient httpClient) {
		this.properties = properties;
		this.objectMapper = objectMapper;
		this.httpClient = httpClient;
	}

	@EventListener(ApplicationReadyEvent.class)
	void verifyConfiguration() {
		if (!properties.enabled()) {
			return;
		}
		if (isBlank(properties.brevoApiKey())) {
			log.warn("MAIL_ENABLED=true and MAIL_PROVIDER=brevo-api, but BREVO_API_KEY is blank; "
					+ "password reset emails cannot be sent.");
		}
	}

	@Override
	public void sendPasswordResetEmail(String toEmail, String resetUrl) {
		if (isBlank(toEmail) || isBlank(resetUrl)) {
			throw new IllegalArgumentException("Recipient email and reset URL must not be blank.");
		}
		sendViaBrevo(toEmail, SmtpEmailService.RESET_SUBJECT, """
				We received a request to reset your Cognidesk AI account password.

				Open the link below within 15 minutes to choose a new password:
				%s

				For your security, this link works once and cannot be reused.
				If you did not request a password reset, you can safely ignore this email.
				""".formatted(resetUrl));
	}

	@Override
	public void sendPasswordResetOtpEmail(String toEmail, String otp) {
		if (isBlank(toEmail) || isBlank(otp)) {
			throw new IllegalArgumentException("Recipient email and OTP must not be blank.");
		}
		sendViaBrevo(toEmail, SmtpEmailService.RESET_OTP_SUBJECT, """
				We received a request to reset your Cognidesk AI account password.

				Your 6-digit verification code is: %s

				This code expires in 5 minutes and can only be used once.
				If you did not request a password reset, you can safely ignore this email.
				""".formatted(otp));
	}

	private void sendViaBrevo(String toEmail, String subject, String textContent) {
		if (!properties.enabled()) {
			log.info("Mail delivery is disabled (MAIL_ENABLED=false); skipping password reset email.");
			return;
		}
		if (isBlank(properties.brevoApiKey())) {
			log.warn("Cannot send password reset email via Brevo API because BREVO_API_KEY is blank.");
			return;
		}

		try {
			String payload = objectMapper.writeValueAsString(Map.of(
					"sender", Map.of("email", properties.from(), "name", "Cognidesk AI"),
					"to", List.of(Map.of("email", toEmail)),
					"subject", subject,
					"textContent", textContent));

			HttpRequest request = HttpRequest.newBuilder(BREVO_EMAIL_ENDPOINT)
				.timeout(Duration.ofMillis(properties.timeoutMs()))
				.header("api-key", properties.brevoApiKey())
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(payload))
				.build();

			HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() >= 200 && response.statusCode() < 300) {
				log.info("Dispatched password reset email via Brevo HTTPS API (status={})", response.statusCode());
			}
			else {
				log.warn("Brevo HTTPS API rejected password reset email (status={})", response.statusCode());
			}
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			log.warn("Brevo HTTPS API request interrupted ({})", ex.getClass().getSimpleName());
		}
		catch (IOException ex) {
			log.warn("Failed to deliver password reset email via Brevo HTTPS API ({}: {})",
					ex.getClass().getSimpleName(), ex.getMessage());
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
