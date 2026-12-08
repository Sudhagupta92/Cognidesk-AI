package io.github.viveksadhu9725.helpdesk.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.ObjectMapper;

class BrevoApiEmailServiceTest {

	@Test
	@SuppressWarnings("unchecked")
	void sendsOtpEmailOverHttpsWhenConfigured() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> response = mock(HttpResponse.class);
		when(response.statusCode()).thenReturn(201);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

		var props = new HelpdeskMailProperties(true, "verified@example.com", "https://cognidesk.onrender.com",
				"brevo-api", "xkeysib-test-key", 10_000);
		var service = new BrevoApiEmailService(props, new ObjectMapper(), httpClient);

		service.sendPasswordResetOtpEmail("customer@example.com", "482910");

		ArgumentCaptor<HttpRequest> reqCaptor = ArgumentCaptor.forClass(HttpRequest.class);
		verify(httpClient).send(reqCaptor.capture(), any(HttpResponse.BodyHandler.class));
		HttpRequest sent = reqCaptor.getValue();
		assertThat(sent.uri()).isEqualTo(BrevoApiEmailService.BREVO_EMAIL_ENDPOINT);
		assertThat(sent.headers().firstValue("api-key")).contains("xkeysib-test-key");
	}

	@Test
	@SuppressWarnings("unchecked")
	void skipsWhenDisabledOrApiKeyBlank() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);

		var disabledProps = new HelpdeskMailProperties(false, "", "", "brevo-api", "xkeysib-test", 10_000);
		new BrevoApiEmailService(disabledProps, new ObjectMapper(), httpClient)
			.sendPasswordResetOtpEmail("customer@example.com", "123456");

		var blankKeyProps = new HelpdeskMailProperties(true, "verified@example.com", "https://cognidesk.onrender.com",
				"brevo-api", "   ", 10_000);
		new BrevoApiEmailService(blankKeyProps, new ObjectMapper(), httpClient)
			.sendPasswordResetOtpEmail("customer@example.com", "123456");

		verify(httpClient, never()).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
	}

	@Test
	@SuppressWarnings("unchecked")
	void absorbsNon2xxAndNetworkErrorsWithoutThrowing() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> unauthorized = mock(HttpResponse.class);
		when(unauthorized.statusCode()).thenReturn(401);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(unauthorized);

		var props = new HelpdeskMailProperties(true, "verified@example.com", "https://cognidesk.onrender.com",
				"brevo-api", "xkeysib-bad", 10_000);
		var service = new BrevoApiEmailService(props, new ObjectMapper(), httpClient);

		assertThatCode(() -> service.sendPasswordResetOtpEmail("customer@example.com", "123456"))
			.doesNotThrowAnyException();

		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
			.thenThrow(new IOException("Connection reset"));
		assertThatCode(() -> service.sendPasswordResetOtpEmail("customer@example.com", "123456"))
			.doesNotThrowAnyException();
	}

}
