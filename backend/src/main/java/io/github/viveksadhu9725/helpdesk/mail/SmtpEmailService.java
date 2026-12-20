package io.github.viveksadhu9725.helpdesk.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

/**
 * Spring Boot SMTP implementation of {@link EmailService} supporting authenticated TLS relays
 * (such as Brevo SMTP on port 587 with STARTTLS) as well as unauthenticated local Mailpit testing.
 *
 * <p>Never logs recipient emails, reset links, raw tokens, or SMTP passwords, and handles transport
 * errors without throwing upstream HTTP errors that could enable account enumeration.
 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnExpression(
		"\"${helpdesk.mail.provider:smtp}\" == 'smtp' or \"${helpdesk.mail.provider:smtp}\" == 'mailpit' or \"${helpdesk.mail.provider:smtp}\" == 'brevo'")
public class SmtpEmailService implements EmailService {

	static final String RESET_SUBJECT = "Cognidesk AI - Reset your password";

	static final String RESET_OTP_SUBJECT = "Cognidesk AI - Password Reset Verification Code";

	private static final Logger log = LoggerFactory.getLogger(SmtpEmailService.class);

	private final ObjectProvider<JavaMailSender> mailSenderProvider;

	private final HelpdeskMailProperties properties;

	public SmtpEmailService(ObjectProvider<JavaMailSender> mailSenderProvider, HelpdeskMailProperties properties) {
		this.mailSenderProvider = mailSenderProvider;
		this.properties = properties;
	}

	@EventListener(ApplicationReadyEvent.class)
	void verifyMailConfiguration() {
		if (!properties.enabled()) {
			return;
		}
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		if (mailSender == null) {
			log.error("MAIL_ENABLED=true but the SMTP sender is not configured; OTP email delivery is unavailable.");
			return;
		}
		configureProviderTransport(mailSender);
		if (mailSender instanceof JavaMailSenderImpl impl) {
			if (isBlank(impl.getHost())) {
				log.warn("MAIL_ENABLED=true but MAIL_HOST is blank; password reset emails cannot be sent.");
				return;
			}
			if (isAuthEnabled(impl) && (isBlank(impl.getUsername()) || isBlank(impl.getPassword()))) {
				log.warn(
						"MAIL_ENABLED=true and SMTP authentication is enabled for {}:{}, but MAIL_USERNAME or "
								+ "MAIL_PASSWORD is blank. Configure Brevo SMTP credentials in .env or switch "
								+ "to local Mailpit (MAIL_SMTP_AUTH=false, MAIL_SMTP_STARTTLS=false, MAIL_HOST=localhost, MAIL_PORT=1025).",
						impl.getHost(), impl.getPort());
			}
		}
	}

	@Override
	public void sendPasswordResetEmail(String toEmail, String resetUrl) {
		if (isBlank(toEmail) || isBlank(resetUrl)) {
			throw new IllegalArgumentException("Recipient email and reset URL must not be blank.");
		}
		if (!properties.enabled()) {
			log.info("Mail delivery is disabled (MAIL_ENABLED=false); skipping password reset email.");
			return;
		}
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		configureProviderTransport(mailSender);
		if (mailSender == null || !hasUsableTransportConfig(mailSender)) {
			log.error("Password reset email was not sent: SMTP sender is unavailable or misconfigured.");
			return;
		}

		sendMessage(mailSender, properties.from(), toEmail, RESET_SUBJECT, """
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
		if (!properties.enabled()) {
			log.info("Mail delivery is disabled (MAIL_ENABLED=false); skipping password reset OTP email.");
			return;
		}
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		configureProviderTransport(mailSender);
		if (mailSender == null || !hasUsableTransportConfig(mailSender)) {
			log.error("Password reset OTP email was not sent: SMTP sender is unavailable or misconfigured.");
			return;
		}

		sendMessage(mailSender, properties.from(), toEmail, RESET_OTP_SUBJECT, """
				We received a request to reset your Cognidesk AI account password.

				Your 6-digit verification code is: %s

				This code expires in 5 minutes and can only be used once.
				If you did not request a password reset, you can safely ignore this email.
				""".formatted(otp));
	}

	private void sendMessage(JavaMailSender mailSender, String from, String toEmail, String subject, String text) {
		if (!hasUsableTransportConfig(mailSender)) {
			log.error("Password reset email was not sent: SMTP configuration is incomplete.");
			return;
		}
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(from);
		message.setTo(toEmail);
		message.setSubject(subject);
		message.setText(text);

		try {
			mailSender.send(message);
			log.info("Dispatched password reset email via {}", endpointLabel(mailSender));
		}
		catch (MailAuthenticationException ex) {
			log.error("SMTP authentication failed via {} ({}). Check the Brevo SMTP login and SMTP key.",
					endpointLabel(mailSender), ex.getClass().getSimpleName());
		}
		catch (MailSendException ex) {
			log.error("SMTP rejected or failed to deliver password reset email via {} ({})", endpointLabel(mailSender), safeCauseSummary(ex));
		}
		catch (MailException ex) {
			log.error("SMTP transport failed; password reset email was not sent via {} ({})", endpointLabel(mailSender), safeCauseSummary(ex));
		}
	}

	private void configureProviderTransport(JavaMailSender mailSender) {
		if (!(mailSender instanceof JavaMailSenderImpl impl)) {
			return;
		}
		if (properties.provider().equals("mailpit")) {
			impl.setHost("localhost");
			impl.setPort(1025);
			impl.setUsername("");
			impl.setPassword("");
			impl.getJavaMailProperties().setProperty("mail.smtp.auth", "false");
			impl.getJavaMailProperties().setProperty("mail.smtp.starttls.enable", "false");
			impl.getJavaMailProperties().setProperty("mail.smtp.starttls.required", "false");
		}
		else if (properties.provider().equals("brevo")) {
			impl.setHost("smtp-relay.brevo.com");
			impl.setPort(587);
			impl.setUsername(properties.smtpUsername());
			impl.setPassword(properties.smtpPassword());
			impl.getJavaMailProperties().setProperty("mail.smtp.auth", "true");
			impl.getJavaMailProperties().setProperty("mail.smtp.starttls.enable", "true");
			impl.getJavaMailProperties().setProperty("mail.smtp.starttls.required", "true");
		}
	}

	private static boolean hasUsableTransportConfig(JavaMailSender mailSender) {
		if (!(mailSender instanceof JavaMailSenderImpl impl)) {
			return true;
		}
		if (isBlank(impl.getHost())) {
			log.warn("MAIL_HOST is blank; cannot send password reset email.");
			return false;
		}
		if (isAuthEnabled(impl) && (isBlank(impl.getUsername()) || isBlank(impl.getPassword()))) {
			log.warn(
					"Cannot send password reset email via {}:{} because SMTP authentication is enabled "
							+ "but MAIL_USERNAME or MAIL_PASSWORD is blank.",
					impl.getHost(), impl.getPort());
			return false;
		}
		return true;
	}

	private static boolean isAuthEnabled(JavaMailSenderImpl impl) {
		return Boolean.parseBoolean(impl.getJavaMailProperties().getProperty("mail.smtp.auth", "false"));
	}

	private static String endpointLabel(JavaMailSender mailSender) {
		if (mailSender instanceof JavaMailSenderImpl impl) {
			return "SMTP (" + impl.getHost() + ":" + impl.getPort() + ")";
		}
		return "configured JavaMailSender";
	}

	private static String safeCauseSummary(MailException ex) {
		Throwable cause = ex.getMostSpecificCause();
		// SMTP exception text can contain recipient/message details. Keep diagnostics non-sensitive.
		return cause.getClass().getSimpleName();
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
