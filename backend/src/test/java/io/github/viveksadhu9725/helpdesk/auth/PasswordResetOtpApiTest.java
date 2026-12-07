package io.github.viveksadhu9725.helpdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;
import io.github.viveksadhu9725.helpdesk.user.Role;
import io.github.viveksadhu9725.helpdesk.user.User;
import io.github.viveksadhu9725.helpdesk.user.UserRepository;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@TestPropertySource(properties = {
		"helpdesk.mail.enabled=true",
		"helpdesk.mail.from=helpdesk@test.local",
		"helpdesk.mail.app-base-url=http://localhost:5173"
})
class PasswordResetOtpApiTest {

	private static final String OLD_PASSWORD = "Secret-pass-2026";

	private static final String NEW_PASSWORD = "Fresh-pass-2027";

	private static final String REFRESH_COOKIE = "helpdesk_refresh";

	private static final Pattern OTP_PATTERN = Pattern.compile("code is: (\\d{6})");

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@MockitoBean
	private JavaMailSender mailSender;

	@BeforeEach
	void setUp() {
		reset(mailSender);
	}

	@Test
	void verifiesOtpResetsPasswordRevokesSessionsAndPreventsReuse() {
		User user = createActiveUser();
		String refreshCookie = refreshCookieValue(login(user.getEmail(), OLD_PASSWORD));

		var forgotResult = requestOtp(user.getEmail(), "192.0.2.50");
		assertThat(forgotResult).hasStatusOk();

		String otp = captureSentOtp(user.getEmail());

		assertThat(verifyOtp(user.getEmail(), otp, "192.0.2.50")).hasStatusOk();
		assertThat(resetPassword(user.getEmail(), otp, NEW_PASSWORD, NEW_PASSWORD, "192.0.2.50")).hasStatusOk();

		// Reuse prevented
		assertThat(verifyOtp(user.getEmail(), otp, "192.0.2.50")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(resetPassword(user.getEmail(), otp, "Another-2028", "Another-2028", "192.0.2.50"))
			.hasStatus(HttpStatus.BAD_REQUEST);

		// Old refresh cookie revoked and new password works
		var refreshAfterReset = mvc.post()
			.uri("/api/v1/auth/refresh")
			.header("X-Requested-With", "helpdesk")
			.cookie(new Cookie(REFRESH_COOKIE, refreshCookie))
			.exchange();
		assertThat(refreshAfterReset).hasStatus(HttpStatus.UNAUTHORIZED);

		assertThat(login(user.getEmail(), OLD_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(login(user.getEmail(), NEW_PASSWORD)).hasStatusOk();
	}

	@Test
	void expiredOtpAndUnknownEmailBehaveSecurely() {
		var unknown = requestOtp("unknown-" + UUID.randomUUID() + "@example.com", "192.0.2.51");
		assertThat(unknown).hasStatusOk();
		verify(mailSender, never()).send(any(SimpleMailMessage.class));

		User user = createActiveUser();
		assertThat(requestOtp(user.getEmail(), "192.0.2.51")).hasStatusOk();
		String otp = captureSentOtp(user.getEmail());

		jdbc.update(
				"update password_reset_otps set created_at = now() - interval '10 minutes', expires_at = now() - interval '5 minutes' where user_id = ?",
				user.getId());

		assertThat(verifyOtp(user.getEmail(), otp, "192.0.2.51")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(resetPassword(user.getEmail(), otp, NEW_PASSWORD, NEW_PASSWORD, "192.0.2.51"))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void locksOutOtpAfterMaxFailedAttemptsAndEnforcesRateLimits() {
		User user = createActiveUser();
		assertThat(requestOtp(user.getEmail(), "192.0.2.52")).hasStatusOk();
		String realOtp = captureSentOtp(user.getEmail());
		String wrongOtp = realOtp.equals("000000") ? "111111" : "000000";

		for (int i = 0; i < PasswordResetOtpService.MAX_FAILED_ATTEMPTS; i++) {
			assertThat(verifyOtp(user.getEmail(), wrongOtp, "192.0.2.52")).hasStatus(HttpStatus.BAD_REQUEST);
		}
		// Real OTP is now locked out
		assertThat(verifyOtp(user.getEmail(), realOtp, "192.0.2.52")).hasStatus(HttpStatus.BAD_REQUEST);

		String rateIp = "198.51.100.88";
		String rateEmail = "ratelimit-" + UUID.randomUUID() + "@example.com";
		for (int i = 0; i < PasswordResetOtpRateLimiter.MAX_FORGOT_PER_EMAIL_AND_IP; i++) {
			assertThat(requestOtp(rateEmail, rateIp)).hasStatusOk();
		}
		assertThat(requestOtp(rateEmail, rateIp)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
	}

	private User createActiveUser() {
		return users.save(new User("otp-" + UUID.randomUUID() + "@example.com",
				passwordEncoder.encode(OLD_PASSWORD), "OTP Customer", Role.CUSTOMER));
	}

	private MvcTestResult requestOtp(String email, String ip) {
		return mvc.post()
			.uri("/api/v1/auth/forgot-password")
			.with(req -> {
				req.setRemoteAddr(ip);
				return req;
			})
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("email", email)))
			.exchange();
	}

	private MvcTestResult verifyOtp(String email, String otp, String ip) {
		return mvc.post()
			.uri("/api/v1/auth/forgot-password/verify-otp")
			.with(req -> {
				req.setRemoteAddr(ip);
				return req;
			})
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("email", email, "otp", otp)))
			.exchange();
	}

	private MvcTestResult resetPassword(String email, String otp, String newPwd, String confirmPwd, String ip) {
		return mvc.post()
			.uri("/api/v1/auth/forgot-password/reset-password")
			.with(req -> {
				req.setRemoteAddr(ip);
				return req;
			})
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(
					Map.of("email", email, "otp", otp, "newPassword", newPwd, "confirmPassword", confirmPwd)))
			.exchange();
	}

	private MvcTestResult login(String email, String password) {
		return mvc.post()
			.uri("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("email", email, "password", password)))
			.exchange();
	}

	private String captureSentOtp(String expectedEmail) {
		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, times(1)).send(captor.capture());
		SimpleMailMessage msg = captor.getValue();
		assertThat(msg.getTo()).containsExactly(expectedEmail);
		Matcher matcher = OTP_PATTERN.matcher(msg.getText());
		assertThat(matcher.find()).as("6-digit OTP in email body").isTrue();
		return matcher.group(1);
	}

	private static String refreshCookieValue(MvcTestResult loginResult) {
		assertThat(loginResult).hasStatusOk();
		String header = loginResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		assertThat(header).isNotNull();
		return header.substring((REFRESH_COOKIE + "=").length(), header.indexOf(';'));
	}

}
