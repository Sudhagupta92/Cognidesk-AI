package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;
import io.github.viveksadhu9725.helpdesk.TestUsers;
import io.github.viveksadhu9725.helpdesk.user.Role;
import io.github.viveksadhu9725.helpdesk.user.User;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class RagAssistantApiTest {

	private static final String ASK_URL = "/api/v1/ai/ask";

	private static final String KB_URL = "/api/v1/kb/documents";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@BeforeEach
	@AfterEach
	void cleanKnowledgeBase() {
		jdbc.update("DELETE FROM ai.kb_documents");
	}

	@Test
	void enforcesAuthenticationActiveAccountAndQuestionValidation() {
		assertProblem(mvc.post()
			.uri(ASK_URL)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("question", "How do I reset my password?")))
			.exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

		User disabledCustomer = testUsers.create(Role.CUSTOMER);
		String token = testUsers.bearer(disabledCustomer);
		jdbc.update("UPDATE users SET active = false WHERE id = ?", disabledCustomer.getId());

		assertProblem(ask(token, Map.of("question", "How do I reset my password?")), HttpStatus.FORBIDDEN, "FORBIDDEN");

		String customer = testUsers.bearer(Role.CUSTOMER);
		assertProblem(ask(customer, Map.of("question", "   ")), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(ask(customer, Map.of("question", "hi")), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(ask(customer, Map.of("question", "How do I reset password?", "topK", 0)),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
	}

	@Test
	void answersGroundedQuestionsWithVerifiedCitationsAndDeclinesUnknownQuestions() throws Exception {
		String admin = testUsers.bearer(Role.ADMIN);

		String wifiMd = """
				# Campus Connectivity
				## Eduroam Wi-Fi Setup
				Connect to eduroam wireless using your institutional email and portal password.
				If authentication fails, forget the Wi-Fi network and sign in again.
				""";
		var mdResp = mvc.post()
			.uri(KB_URL)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.multipart()
			.file(new MockMultipartFile("file", "wifi.md", "text/markdown", wifiMd.getBytes(StandardCharsets.UTF_8)))
			.param("title", "Campus Connectivity Guide")
			.exchange();
		assertThat(mdResp).hasStatus(HttpStatus.CREATED);
		long wifiDocId = body(mdResp).get("id").asLong();

		byte[] refundPdf = DocumentTextExtractorTest.createPdf(
				"Tuition fee refund requests require form R12 within 14 days.");
		var pdfResp = mvc.post()
			.uri(KB_URL)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.multipart()
			.file(new MockMultipartFile("file", "refunds.pdf", "application/pdf", refundPdf))
			.param("title", "Fee Refund Policy")
			.exchange();
		assertThat(pdfResp).hasStatus(HttpStatus.CREATED);
		long refundDocId = body(pdfResp).get("id").asLong();

		for (Role role : List.of(Role.CUSTOMER, Role.AGENT, Role.ADMIN)) {
			String token = testUsers.bearer(role);
			var result = ask(token, Map.of("question", "How do I connect to eduroam Wi-Fi with my portal password?"));

			assertThat(result).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
			JsonNode response = body(result);
			assertThat(response.get("answered").asBoolean()).isTrue();
			assertThat(response.get("provider").asString()).isEqualTo("fake");
			assertThat(response.get("semanticMode").asBoolean()).isFalse();
			assertThat(response.get("answer").asString()).contains("eduroam");
			assertThat(response.get("citations").size()).isGreaterThanOrEqualTo(1);

			JsonNode citation = response.get("citations").get(0);
			assertThat(citation.get("documentId").asLong()).isEqualTo(wifiDocId);
			assertThat(citation.get("documentTitle").asString()).isEqualTo("Campus Connectivity Guide");
			assertThat(citation.get("sectionTitle").asString()).isEqualTo("Eduroam Wi-Fi Setup");
			assertThat(citation.get("chunkIndex").asInt()).isEqualTo(0);
			assertThat(citation.get("excerpt").asString()).contains("eduroam");
			assertThat(citation.has("similarityScore")).isTrue();
		}

		// PDF source citations include Page label
		String customer = testUsers.bearer(Role.CUSTOMER);
		var refundAsk = ask(customer, Map.of("question", "What form is required for tuition fee refund requests?"));
		assertThat(refundAsk).hasStatusOk();
		JsonNode refundBody = body(refundAsk);
		assertThat(refundBody.get("answered").asBoolean()).isTrue();
		assertThat(refundBody.get("citations").get(0).get("documentId").asLong()).isEqualTo(refundDocId);
		assertThat(refundBody.get("citations").get(0).get("documentTitle").asString()).isEqualTo("Fee Refund Policy");
		assertThat(refundBody.get("citations").get(0).get("sectionTitle").asString()).isEqualTo("Page 1");

		// Question with no relevant context returns clear insufficient-info answer and empty citations
		var unknownAsk = ask(customer, Map.of("question", "What is the campus astronomy telescope schedule?"));
		assertThat(unknownAsk).hasStatusOk();
		JsonNode unknownBody = body(unknownAsk);
		assertThat(unknownBody.get("answered").asBoolean()).isFalse();
		assertThat(unknownBody.get("answer").asString()).contains("does not contain sufficient information");
		assertThat(unknownBody.get("citations")).isEmpty();

		// Deactivating a document immediately stops it from appearing in RAG answers
		mvc.patch()
			.uri(KB_URL + "/" + refundDocId)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("active", false)))
			.exchange();

		var afterDeactivate = ask(customer, Map.of("question", "What form is required for tuition fee refund requests?"));
		assertThat(afterDeactivate).hasStatusOk();
		assertThat(body(afterDeactivate).get("answered").asBoolean()).isFalse();
		assertThat(body(afterDeactivate).get("citations")).isEmpty();

		// Deleting a document also removes all chunks so it cannot be cited
		assertThat(mvc.delete().uri(KB_URL + "/" + wifiDocId).header(HttpHeaders.AUTHORIZATION, admin).exchange())
			.hasStatus(HttpStatus.NO_CONTENT);
		var afterDelete = ask(customer, Map.of("question", "How do I connect to eduroam Wi-Fi with my portal password?"));
		assertThat(afterDelete).hasStatusOk();
		assertThat(body(afterDelete).get("answered").asBoolean()).isFalse();
		assertThat(body(afterDelete).get("citations")).isEmpty();
	}

	private MvcTestResult ask(String bearer, Map<String, Object> payload) {
		return mvc.post()
			.uri(ASK_URL)
			.header(HttpHeaders.AUTHORIZATION, bearer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(payload))
			.exchange();
	}

	private JsonNode body(MvcTestResult result) {
		return json.readTree(result.getResponse().getContentAsByteArray());
	}

	private void assertProblem(MvcTestResult result, HttpStatus status, String expectedCode) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(body(result).get("code").asString()).isEqualTo(expectedCode);
	}

}
