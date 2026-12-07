package io.github.viveksadhu9725.helpdesk.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;
import io.github.viveksadhu9725.helpdesk.TestUsers;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class AdminResetPasswordApiTest {

	private static final String OLD_PASSWORD = "Secret-pass-2026";

	private static final String NEW_PASSWORD = "Fresh-pass-2027";

	private static final String REFRESH_COOKIE = "helpdesk_refresh";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private UserRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@Test
	void adminResetsUserPasswordAndRevokesExistingRefreshSessions() {
		String adminBearer = testUsers.bearer(Role.ADMIN);
		User target = users.save(new User("target-" + UUID.randomUUID() + "@example.com",
				passwordEncoder.encode(OLD_PASSWORD), "Target Customer", Role.CUSTOMER));

		String refreshCookie = refreshCookieValue(login(target.getEmail(), OLD_PASSWORD));

		var resetResult = mvc.post()
			.uri("/api/v1/users/{id}/reset-password", target.getId())
			.header(HttpHeaders.AUTHORIZATION, adminBearer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("newPassword", NEW_PASSWORD)))
			.exchange();

		assertThat(resetResult).hasStatus(HttpStatus.NO_CONTENT);

		Integer activeRefreshCount = jdbc.queryForObject(
				"select count(*) from refresh_tokens where user_id = ? and revoked_at is null",
				Integer.class, target.getId());
		assertThat(activeRefreshCount).isZero();

		var refreshAfterReset = mvc.post()
			.uri("/api/v1/auth/refresh")
			.header("X-Requested-With", "helpdesk")
			.cookie(new Cookie(REFRESH_COOKIE, refreshCookie))
			.exchange();
		assertThat(refreshAfterReset).hasStatus(HttpStatus.UNAUTHORIZED);

		assertThat(login(target.getEmail(), OLD_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(login(target.getEmail(), NEW_PASSWORD)).hasStatusOk();
	}

	@Test
	void customerAndAgentCannotResetUserPasswords() {
		User target = testUsers.create(Role.CUSTOMER);

		for (Role role : new Role[] { Role.CUSTOMER, Role.AGENT }) {
			var result = mvc.post()
				.uri("/api/v1/users/{id}/reset-password", target.getId())
				.header(HttpHeaders.AUTHORIZATION, testUsers.bearer(role))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("newPassword", NEW_PASSWORD)))
				.exchange();
			assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		}
	}

	@Test
	void rejectsWeakPasswordAndUnknownUser() {
		String adminBearer = testUsers.bearer(Role.ADMIN);
		User target = testUsers.create(Role.AGENT);

		var weakResult = mvc.post()
			.uri("/api/v1/users/{id}/reset-password", target.getId())
			.header(HttpHeaders.AUTHORIZATION, adminBearer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("newPassword", "short")))
			.exchange();
		assertThat(weakResult).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(weakResult).bodyJson().extractingPath("$.code").asString().isEqualTo("VALIDATION_FAILED");

		var notFoundResult = mvc.post()
			.uri("/api/v1/users/{id}/reset-password", 999999L)
			.header(HttpHeaders.AUTHORIZATION, adminBearer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("newPassword", NEW_PASSWORD)))
			.exchange();
		assertThat(notFoundResult).hasStatus(HttpStatus.NOT_FOUND);
	}

	private MvcTestResult login(String email, String password) {
		return mvc.post()
			.uri("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("email", email, "password", password)))
			.exchange();
	}

	private static String refreshCookieValue(MvcTestResult loginResult) {
		assertThat(loginResult).hasStatusOk();
		String header = loginResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		assertThat(header).isNotNull();
		return header.substring((REFRESH_COOKIE + "=").length(), header.indexOf(';'));
	}

}
