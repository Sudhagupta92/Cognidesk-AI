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
class KnowledgeBaseApiTest {

	private static final String URL = "/api/v1/kb/documents";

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
	void unauthenticatedAndNonAdminRequestsAreRejected() {
		assertProblem(mvc.get().uri(URL).exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

		for (Role nonAdmin : List.of(Role.CUSTOMER, Role.AGENT)) {
			String token = testUsers.bearer(nonAdmin);
			assertProblem(mvc.get().uri(URL).header(HttpHeaders.AUTHORIZATION, token).exchange(),
					HttpStatus.FORBIDDEN, "FORBIDDEN");

			var file = new MockMultipartFile("file", "guide.txt", "text/plain",
					"Support hours are 9 AM to 5 PM.".getBytes(StandardCharsets.UTF_8));
			assertProblem(mvc.post()
				.uri(URL)
				.header(HttpHeaders.AUTHORIZATION, token)
				.multipart()
				.file(file)
				.exchange(), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}
	}

	@Test
	void demotedAdminIsRefusedByActiveAdminCheck() {
		User admin = testUsers.create(Role.ADMIN);
		String staleToken = testUsers.bearer(admin);
		jdbc.update("UPDATE users SET role = 'AGENT' WHERE id = ?", admin.getId());

		assertProblem(mvc.get().uri(URL).header(HttpHeaders.AUTHORIZATION, staleToken).exchange(),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	@Test
	void adminUploadsListsInspectsTogglesAndDeletesPdfTxtAndMarkdown() throws Exception {
		String admin = testUsers.bearer(Role.ADMIN);
		Long categoryId = jdbc.queryForObject("SELECT id FROM categories WHERE name = 'Technical'", Long.class);

		// 1. Markdown upload
		String mdContent = """
				# Wi-Fi Guide
				## Connect to Eduroam
				Use your institutional email address and portal password to connect to eduroam.
				""";
		var mdFile = new MockMultipartFile("file", "eduroam-guide.md", "application/octet-stream",
				mdContent.getBytes(StandardCharsets.UTF_8));

		var mdResp = mvc.post()
			.uri(URL)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.multipart()
			.file(mdFile)
			.param("title", "Eduroam Wi-Fi Setup")
			.param("categoryId", String.valueOf(categoryId))
			.exchange();

		assertThat(mdResp).hasStatus(HttpStatus.CREATED);
		JsonNode mdBody = body(mdResp);
		long mdId = mdBody.get("id").asLong();
		assertThat(mdResp).hasHeader(HttpHeaders.LOCATION, URL + "/" + mdId);
		assertThat(mdBody.get("title").asString()).isEqualTo("Eduroam Wi-Fi Setup");
		assertThat(mdBody.get("sourceType").asString()).isEqualTo("MD");
		assertThat(mdBody.get("active").asBoolean()).isTrue();
		assertThat(mdBody.get("chunkCount").asInt()).isGreaterThanOrEqualTo(1);
		assertThat(mdBody.get("category").get("id").asLong()).isEqualTo(categoryId);

		// 2. TXT upload
		var txtFile = new MockMultipartFile("file", "library_faq.txt", "text/plain",
				"Library study rooms can be reserved up to 48 hours ahead.".getBytes(StandardCharsets.UTF_8));
		var txtResp = mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(txtFile).exchange();
		assertThat(txtResp).hasStatus(HttpStatus.CREATED);
		long txtId = body(txtResp).get("id").asLong();
		assertThat(body(txtResp).get("sourceType").asString()).isEqualTo("TXT");

		// 3. Real PDF upload
		byte[] pdfBytes = DocumentTextExtractorTest.createPdf(
				"Fee refund forms must reach the accounts desk within 14 days.");
		var pdfFile = new MockMultipartFile("file", "fee-refunds.pdf", "application/pdf", pdfBytes);
		var pdfResp = mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(pdfFile).exchange();
		assertThat(pdfResp).hasStatus(HttpStatus.CREATED);
		long pdfId = body(pdfResp).get("id").asLong();
		assertThat(body(pdfResp).get("sourceType").asString()).isEqualTo("PDF");

		// 4. List & filter
		var listAll = mvc.get().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).exchange();
		assertThat(listAll).hasStatusOk();
		assertThat(body(listAll).get("totalElements").asInt()).isEqualTo(3);

		var filterPdf = mvc.get().uri(URL + "?sourceType=PDF&q=fee").header(HttpHeaders.AUTHORIZATION, admin).exchange();
		assertThat(filterPdf).hasStatusOk();
		assertThat(body(filterPdf).get("totalElements").asInt()).isEqualTo(1);
		assertThat(body(filterPdf).get("content").get(0).get("id").asLong()).isEqualTo(pdfId);

		// 5. Detail view includes chunk previews without vectors
		var detail = mvc.get().uri(URL + "/" + mdId).header(HttpHeaders.AUTHORIZATION, admin).exchange();
		assertThat(detail).hasStatusOk();
		JsonNode detailBody = body(detail);
		assertThat(detailBody.get("chunks").size()).isGreaterThanOrEqualTo(1);
		assertThat(detailBody.get("chunks").get(0).get("sectionTitle").asString()).isEqualTo("Connect to Eduroam");
		assertThat(detailBody.get("chunks").get(0).has("embedding")).isFalse();

		// 6. Deactivate & verify active filter
		var deactivated = mvc.patch()
			.uri(URL + "/" + txtId)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("active", false)))
			.exchange();
		assertThat(deactivated).hasStatusOk();
		assertThat(body(deactivated).get("active").asBoolean()).isFalse();

		var activeOnly = mvc.get().uri(URL + "?active=true").header(HttpHeaders.AUTHORIZATION, admin).exchange();
		assertThat(body(activeOnly).get("totalElements").asInt()).isEqualTo(2);

		// 7. Delete cascades chunks safely
		Integer chunksBefore = jdbc.queryForObject("SELECT count(*) FROM ai.kb_chunks WHERE document_id = ?",
				Integer.class, pdfId);
		assertThat(chunksBefore).isGreaterThanOrEqualTo(1);

		var deleted = mvc.delete().uri(URL + "/" + pdfId).header(HttpHeaders.AUTHORIZATION, admin).exchange();
		assertThat(deleted).hasStatus(HttpStatus.NO_CONTENT);

		Integer chunksAfter = jdbc.queryForObject("SELECT count(*) FROM ai.kb_chunks WHERE document_id = ?",
				Integer.class, pdfId);
		assertThat(chunksAfter).isZero();
		assertProblem(mvc.get().uri(URL + "/" + pdfId).header(HttpHeaders.AUTHORIZATION, admin).exchange(),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void rejectsInvalidEmptyDuplicateAndCorruptUploadsWithoutOrphanDbRows() {
		String admin = testUsers.bearer(Role.ADMIN);

		var empty = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
		assertProblem(mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(empty).exchange(),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		var unsupported = new MockMultipartFile("file", "archive.zip", "application/zip", "zipdata".getBytes());
		assertProblem(
				mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(unsupported).exchange(),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		var corruptPdf = new MockMultipartFile("file", "corrupt.pdf", "application/pdf", "%PDF-1.7 broken".getBytes());
		assertProblem(
				mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(corruptPdf).exchange(),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		var validWithMissingCategory = new MockMultipartFile("file", "valid.txt", "text/plain",
				"Valid helpdesk content that must not persist when category is missing.".getBytes(StandardCharsets.UTF_8));
		assertProblem(mvc.post()
			.uri(URL)
			.header(HttpHeaders.AUTHORIZATION, admin)
			.multipart()
			.file(validWithMissingCategory)
			.param("categoryId", "999999999")
			.exchange(), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		assertProblem(mvc.get().uri(URL + "?sort=unknownField").header(HttpHeaders.AUTHORIZATION, admin).exchange(),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		Integer docsAfterFailures = jdbc.queryForObject("SELECT count(*) FROM ai.kb_documents", Integer.class);
		Integer chunksAfterFailures = jdbc.queryForObject("SELECT count(*) FROM ai.kb_chunks", Integer.class);
		assertThat(docsAfterFailures).isZero();
		assertThat(chunksAfterFailures).isZero();

		// Duplicate content must return 409 CONFLICT
		byte[] uniqueBytes = "Campus parking permits expire at the end of May each year.".getBytes(StandardCharsets.UTF_8);
		var first = new MockMultipartFile("file", "parking.txt", "text/plain", uniqueBytes);
		var second = new MockMultipartFile("file", "parking-copy.txt", "text/plain", uniqueBytes);

		assertThat(mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(first).exchange())
			.hasStatus(HttpStatus.CREATED);
		assertProblem(
				mvc.post().uri(URL).header(HttpHeaders.AUTHORIZATION, admin).multipart().file(second).exchange(),
				HttpStatus.CONFLICT, "CONFLICT");

		Integer docsAfterDuplicate = jdbc.queryForObject("SELECT count(*) FROM ai.kb_documents", Integer.class);
		assertThat(docsAfterDuplicate).isEqualTo(1);
	}

	private JsonNode body(MvcTestResult result) {
		return json.readTree(result.getResponse().getContentAsByteArray());
	}

	private void assertProblem(MvcTestResult result, HttpStatus status, String expectedCode) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(body(result).get("code").asString()).isEqualTo(expectedCode);
	}

}
