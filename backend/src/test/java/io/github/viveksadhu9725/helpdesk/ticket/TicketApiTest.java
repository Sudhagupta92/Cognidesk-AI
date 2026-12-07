package io.github.viveksadhu9725.helpdesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;
import io.github.viveksadhu9725.helpdesk.TestUsers;
import io.github.viveksadhu9725.helpdesk.user.Role;
import io.github.viveksadhu9725.helpdesk.user.User;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class TicketApiTest {

	private static final String URL = "/api/v1/tickets";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@Test
	void unauthenticatedRequestsReturnUnauthorized() {
		assertProblem(mvc.get().uri(URL).exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		assertProblem(mvc.post().uri(URL).exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	@Test
	void customerCreatesTicketWithGeneratedNumberAndSlaDeadlines() {
		User customer = testUsers.create(Role.CUSTOMER);
		String token = testUsers.bearer(customer);
		long categoryId = activeCategoryId();
		String uniqueSubject = "Wi-Fi issue " + UUID.randomUUID().toString().substring(0, 8);

		var result = post(token, Map.of(
				"subject", "  " + uniqueSubject + "  ",
				"description", "  Cannot reach the portal from Lab 3.  ",
				"categoryId", categoryId,
				"priority", "HIGH"));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		JsonNode body = body(result);
		long id = body.get("id").asLong();
		assertThat(result).hasHeader(HttpHeaders.LOCATION, URL + "/" + id);
		assertThat(body.get("ticketNumber").asString()).matches("^HD-[0-9]+$");
		assertThat(body.get("subject").asString()).isEqualTo(uniqueSubject);
		assertThat(body.get("description").asString()).isEqualTo("Cannot reach the portal from Lab 3.");
		assertThat(body.get("category").get("id").asLong()).isEqualTo(categoryId);
		assertThat(body.get("priority").asString()).isEqualTo("HIGH");
		assertThat(body.get("status").asString()).isEqualTo("OPEN");
		assertThat(body.get("customer").get("id").asLong()).isEqualTo(customer.getId());
		assertThat(body.get("assignedAgent").isNull()).isTrue();
		assertThat(body.get("firstResponseDueAt").asString()).isNotBlank();
		assertThat(body.get("resolutionDueAt").asString()).isNotBlank();
		assertThat(body.get("createdAt").asString()).isNotBlank();
	}

	@Test
	void onlyCustomersMayCreateTickets() {
		long categoryId = activeCategoryId();
		for (Role role : List.of(Role.AGENT, Role.ADMIN)) {
			var result = post(testUsers.bearer(role), Map.of(
					"subject", "Staff test",
					"description", "Details",
					"categoryId", categoryId,
					"priority", "LOW"));
			assertProblem(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
		}
	}

	@Test
	void createValidatesFieldsAndRejectsInactiveCategories() {
		String customer = testUsers.bearer(Role.CUSTOMER);
		String admin = testUsers.bearer(Role.ADMIN);

		var blank = post(customer, Map.of(
				"subject", "   ",
				"description", "  ",
				"categoryId", activeCategoryId(),
				"priority", "MEDIUM"));
		assertProblem(blank, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(blank).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactlyInAnyOrder("subject",
				"description");

		var badPriority = post(customer, Map.of(
				"subject", "Valid subject",
				"description", "Valid description",
				"categoryId", activeCategoryId(),
				"priority", "CRITICAL"));
		assertProblem(badPriority, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(badPriority).bodyJson().extractingPath("$.errors[0].field").isEqualTo("priority");

		var createdCat = mvc.post()
			.uri("/api/v1/categories")
			.header(HttpHeaders.AUTHORIZATION, admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("name", "Inactive-" + UUID.randomUUID().toString().substring(0, 8),
					"description", "Temp")))
			.exchange();
		long inactiveCatId = body(createdCat).get("id").asLong();
		mvc.patch()
			.uri("/api/v1/categories/{id}", inactiveCatId)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("active", false)))
			.exchange();

		var inactiveResult = post(customer, Map.of(
				"subject", "Valid subject",
				"description", "Valid description",
				"categoryId", inactiveCatId,
				"priority", "LOW"));
		assertProblem(inactiveResult, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(inactiveResult).bodyJson().extractingPath("$.errors[0].field").isEqualTo("categoryId");
	}

	@Test
	void customersOnlySeeTheirOwnTicketsWhileAgentsAndAdminsSeeAll() {
		User customerA = testUsers.create(Role.CUSTOMER);
		User customerB = testUsers.create(Role.CUSTOMER);
		String tokenA = testUsers.bearer(customerA);
		String tokenB = testUsers.bearer(customerB);
		String agent = testUsers.bearer(Role.AGENT);
		String admin = testUsers.bearer(Role.ADMIN);

		String marker = "Marker-" + UUID.randomUUID().toString().substring(0, 8);
		long ticketA = idOf(createTicket(tokenA, marker + " A", "LOW"));
		long ticketB = idOf(createTicket(tokenB, marker + " B", "URGENT"));

		// Customer A sees only A, cannot view B
		assertThat(ids(get(tokenA, URL + "?q=" + marker))).containsExactly(ticketA);
		assertThat(get(tokenA, URL + "/" + ticketA)).hasStatusOk();
		assertProblem(get(tokenA, URL + "/" + ticketB), HttpStatus.FORBIDDEN, "FORBIDDEN");

		// Agent and Admin see both
		assertThat(ids(get(agent, URL + "?q=" + marker))).containsExactlyInAnyOrder(ticketA, ticketB);
		assertThat(ids(get(admin, URL + "?q=" + marker))).containsExactlyInAnyOrder(ticketA, ticketB);
		assertThat(get(agent, URL + "/" + ticketB)).hasStatusOk();
		assertThat(get(admin, URL + "/" + ticketA)).hasStatusOk();
	}

	@Test
	void agentsAndAdminsManageTicketsAndEnforceWorkflow() {
		User customer = testUsers.create(Role.CUSTOMER);
		User agent = testUsers.create(Role.AGENT);
		String customerToken = testUsers.bearer(customer);
		String agentToken = testUsers.bearer(agent);
		String adminToken = testUsers.bearer(Role.ADMIN);

		long ticketId = idOf(createTicket(customerToken, "Workflow " + UUID.randomUUID().toString().substring(0, 6),
				"LOW"));

		// Customer cannot patch ticket
		assertProblem(patch(customerToken, ticketId, Map.of("status", "IN_PROGRESS")), HttpStatus.FORBIDDEN,
				"FORBIDDEN");

		// Agent assigns to self and moves to IN_PROGRESS
		var assigned = patch(agentToken, ticketId, Map.of("assignedAgentId", agent.getId(), "status", "IN_PROGRESS"));
		assertThat(assigned).hasStatusOk();
		JsonNode assignedBody = body(assigned);
		assertThat(assignedBody.get("assignedAgent").get("id").asLong()).isEqualTo(agent.getId());
		assertThat(assignedBody.get("status").asString()).isEqualTo("IN_PROGRESS");
		assertThat(assignedBody.get("firstRespondedAt").asString()).isNotBlank();

		// Cannot assign to a customer
		assertProblem(patch(agentToken, ticketId, Map.of("assignedAgentId", customer.getId())), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");

		// Admin escalates priority to URGENT, unassigns, and resolves
		var updated = patch(adminToken, ticketId,
				Map.of("priority", "URGENT", "unassign", true, "status", "RESOLVED"));
		assertThat(updated).hasStatusOk();
		JsonNode updatedBody = body(updated);
		assertThat(updatedBody.get("priority").asString()).isEqualTo("URGENT");
		assertThat(updatedBody.get("assignedAgent").isNull()).isTrue();
		assertThat(updatedBody.get("status").asString()).isEqualTo("RESOLVED");
		assertThat(updatedBody.get("resolvedAt").asString()).isNotBlank();

		// Customer can reopen a resolved ticket, then close it
		var reopened = mvc.post()
			.uri(URL + "/{id}/reopen", ticketId)
			.header(HttpHeaders.AUTHORIZATION, customerToken)
			.exchange();
		assertThat(reopened).hasStatusOk();
		assertThat(body(reopened).get("status").asString()).isEqualTo("OPEN");

		var closed = mvc.post()
			.uri(URL + "/{id}/close", ticketId)
			.header(HttpHeaders.AUTHORIZATION, customerToken)
			.exchange();
		assertThat(closed).hasStatusOk();
		assertThat(body(closed).get("status").asString()).isEqualTo("CLOSED");
		assertThat(body(closed).get("closedAt").asString()).isNotBlank();

		// Closed ticket cannot transition back
		assertProblem(patch(adminToken, ticketId, Map.of("status", "OPEN")), HttpStatus.CONFLICT,
				"INVALID_STATUS_TRANSITION");
		assertProblem(
				mvc.post()
					.uri(URL + "/{id}/reopen", ticketId)
					.header(HttpHeaders.AUTHORIZATION, customerToken)
					.exchange(),
				HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION");
	}

	@Test
	void deletingACategoryInUseDeactivatesInsteadOfDeleting() {
		String admin = testUsers.bearer(Role.ADMIN);
		String customer = testUsers.bearer(Role.CUSTOMER);
		String catName = "UsedCat-" + UUID.randomUUID().toString().substring(0, 8);
		long catId = body(mvc.post()
			.uri("/api/v1/categories")
			.header(HttpHeaders.AUTHORIZATION, admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("name", catName, "description", "In use")))
			.exchange()).get("id").asLong();

		post(customer, Map.of("subject", "Cat test", "description", "Testing category FK", "categoryId", catId,
				"priority", "MEDIUM"));

		var deleted = mvc.delete()
			.uri("/api/v1/categories/{id}", catId)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.exchange();
		assertThat(deleted).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(jdbc.queryForObject("select active from categories where id = ?", Boolean.class, catId)).isFalse();
	}

	// --- helpers ---

	private long activeCategoryId() {
		return jdbc.queryForObject("select id from categories where active = true order by id limit 1", Long.class);
	}

	private MvcTestResult createTicket(String token, String subject, String priority) {
		return post(token, Map.of(
				"subject", subject,
				"description", "Detailed description for " + subject,
				"categoryId", activeCategoryId(),
				"priority", priority));
	}

	private MvcTestResult get(String token, String uri) {
		return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, token).exchange();
	}

	private MvcTestResult post(String token, Map<String, ?> body) {
		return mvc.post()
			.uri(URL)
			.header(HttpHeaders.AUTHORIZATION, token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(body))
			.exchange();
	}

	private MvcTestResult patch(String token, long id, Map<String, ?> body) {
		return mvc.patch()
			.uri(URL + "/{id}", id)
			.header(HttpHeaders.AUTHORIZATION, token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(body))
			.exchange();
	}

	private JsonNode body(MvcTestResult result) {
		return json.readTree(result.getResponse().getContentAsByteArray());
	}

	private long idOf(MvcTestResult created) {
		assertThat(created).hasStatus(HttpStatus.CREATED);
		return body(created).get("id").asLong();
	}

	private List<Long> ids(MvcTestResult result) {
		assertThat(result).hasStatusOk();
		return body(result).get("content").valueStream().map(item -> item.get("id").asLong()).toList();
	}

	private static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
	}

}
