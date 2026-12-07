package io.github.viveksadhu9725.helpdesk.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpEmailServiceTest {

	@Test
	void sendsResetEmailWithResetLinkWhenEnabled() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(true, "helpdesk@example.com", "https://helpdesk.example.com");
		var service = new SmtpEmailService(provider, props);

		service.sendPasswordResetEmail("asha@example.com", "https://helpdesk.example.com/reset-password?token=tok123");

		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(captor.capture());
		SimpleMailMessage sent = captor.getValue();
		assertThat(sent.getFrom()).isEqualTo("helpdesk@example.com");
		assertThat(sent.getTo()).containsExactly("asha@example.com");
		assertThat(sent.getSubject()).isEqualTo(SmtpEmailService.RESET_SUBJECT);
		assertThat(sent.getText()).contains("https://helpdesk.example.com/reset-password?token=tok123");
	}

	@Test
	void doesNothingWhenDisabled() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(false, "", "");
		var service = new SmtpEmailService(provider, props);

		service.sendPasswordResetEmail("asha@example.com", "http://localhost:5173/reset-password?token=tok123");

		verify(mailSender, never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void absorbsSmtpDeliveryExceptionsWithoutThrowing() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(SimpleMailMessage.class));
		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(true, "helpdesk@localhost", "http://localhost:5173");
		var service = new SmtpEmailService(provider, props);

		assertThatCode(() -> service.sendPasswordResetEmail("asha@example.com",
				"http://localhost:5173/reset-password?token=tok123"))
			.doesNotThrowAnyException();
	}

	@Test
	void absorbsSmtpAuthenticationFailureWithoutThrowing() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		doThrow(new MailAuthenticationException("Invalid app password"))
			.when(mailSender)
			.send(any(SimpleMailMessage.class));
		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(true, "sender@gmail.com", "http://localhost:5173");
		var service = new SmtpEmailService(provider, props);

		assertThatCode(() -> service.sendPasswordResetEmail("asha@example.com",
				"http://localhost:5173/reset-password?token=tok123"))
			.doesNotThrowAnyException();
	}

	@Test
	void skipsSendWhenSmtpAuthEnabledWithoutCredentials() {
		JavaMailSenderImpl mailSender = org.mockito.Mockito.spy(new JavaMailSenderImpl());
		mailSender.setHost("smtp-relay.brevo.com");
		mailSender.setPort(587);
		mailSender.setUsername("sender@gmail.com");
		mailSender.setPassword("");
		Properties javaMailProps = new Properties();
		javaMailProps.setProperty("mail.smtp.auth", "true");
		mailSender.setJavaMailProperties(javaMailProps);

		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(true, "sender@gmail.com", "http://localhost:5173");
		var service = new SmtpEmailService(provider, props);

		service.sendPasswordResetEmail("asha@example.com", "http://localhost:5173/reset-password?token=tok123");

		verify(mailSender, never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void allowsUnauthenticatedLocalMailpitDeliveryWithoutCredentials() {
		JavaMailSenderImpl mailSender = mock(JavaMailSenderImpl.class);
		Properties javaMailProps = new Properties();
		javaMailProps.setProperty("mail.smtp.auth", "false");
		org.mockito.Mockito.when(mailSender.getHost()).thenReturn("localhost");
		org.mockito.Mockito.when(mailSender.getPort()).thenReturn(1025);
		org.mockito.Mockito.when(mailSender.getJavaMailProperties()).thenReturn(javaMailProps);

		ObjectProvider<JavaMailSender> provider = providerReturning(mailSender);
		var props = new HelpdeskMailProperties(true, "helpdesk@localhost", "http://localhost:5173");
		var service = new SmtpEmailService(provider, props);

		service.sendPasswordResetEmail("asha@example.com", "http://localhost:5173/reset-password?token=tok123");

		verify(mailSender).send(any(SimpleMailMessage.class));
	}

	@SuppressWarnings("unchecked")
	private static ObjectProvider<JavaMailSender> providerReturning(JavaMailSender sender) {
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(sender);
		return provider;
	}

}
