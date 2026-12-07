package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;
import io.github.viveksadhu9725.helpdesk.TestUsers;
import io.github.viveksadhu9725.helpdesk.user.Role;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Full Spring Boot + PostgreSQL + pgvector integration test with {@code helpdesk.rag.provider=gemini}
 * and a mocked {@link GeminiClientAdapter}, verifying zero real external/paid API calls while testing
 * upload indexing, vector retrieval, grounded generation, citations, and 503 resilience.
 */
@IntegrationTest
@TestPropertySource(properties = {
		"helpdesk.rag.provider=gemini",
		"helpdesk.rag.gemini.chat-model=gemini-3.5-flash-lite",
		"helpdesk.rag.gemini.embed-model=gemini-embedding-2"
})
class GeminiRagApiIntegrationTest {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private EmbeddingProvider activeEmbeddingProvider;

	@Autowired
	private GroundedAnswerGenerator activeAnswerGenerator;

	@MockitoBean
	private GeminiClientAdapter geminiClient;

	@BeforeEach
	@AfterEach
	void cleanKnowledgeBase() {
		jdbc.update("DELETE FROM ai.kb_documents");
	}

	@Test
	void uploadsWithGeminiEmbeddingsAndAnswersWithVerifiedCitationsUsingMockedGeminiClient() {
		assertThat(activeEmbeddingProvider).isInstanceOf(GeminiEmbeddingProvider.class);
		assertThat(activeEmbeddingProvider.isSemantic()).isTrue();
		assertThat(activeAnswerGenerator).isInstanceOf(GeminiGroundedAnswerGenerator.class);
		assertThat(activeAnswerGenerator.isGenerativeModel()).isTrue();

		float[] vpnVector = basisVector(12);
		when(geminiClient.embedTexts(anyString(), anyList(), any(EmbeddingProvider.TaskType.class), anyInt()))
			.thenAnswer(inv -> {
				@SuppressWarnings("unchecked")
				List<String> texts = inv.getArgument(1);
				return texts.stream().map(t -> vpnVector).toList();
			});

		String admin = testUsers.bearer(Role.ADMIN);
		var mdFile = new MockMultipartFile(
				"file",
				"campus-vpn.md",
				"text/markdown",
				"""
						# Campus VPN Guide
						## MFA Token Reset
						Open the Security Portal and select Regenerate MFA Token before reconnecting to Campus VPN.
						""".getBytes(StandardCharsets.UTF_8));

		MvcTestResult upload = mvc.post()
			.uri("/api/v1/kb/documents")
			.header(HttpHeaders.AUTHORIZATION, admin)
			.multipart()
			.file(mdFile)
			.param("title", "Campus VPN Guide")
			.exchange();
		assertThat(upload).hasStatus(HttpStatus.CREATED);
		long docId = body(upload).get("id").asLong();

		String recordedProvider = jdbc.queryForObject(
				"SELECT embedding_provider FROM ai.kb_documents WHERE id = ?", String.class, docId);
		String recordedModel = jdbc.queryForObject(
				"SELECT embedding_model FROM ai.kb_documents WHERE id = ?", String.class, docId);
		Integer recordedDim = jdbc.queryForObject(
				"SELECT embedding_dim FROM ai.kb_documents WHERE id = ?", Integer.class, docId);
		assertThat(recordedProvider).isEqualTo("gemini");
		assertThat(recordedModel).isEqualTo("gemini-embedding-2");
		assertThat(recordedDim).isEqualTo(768);

		Long chunkId = jdbc.queryForObject("SELECT id FROM ai.kb_chunks WHERE document_id = ? LIMIT 1",
				Long.class, docId);

		when(geminiClient.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenReturn("""
					{
					  "answered": true,
					  "answer": "To reset your Campus VPN MFA token, open the Security Portal and choose Regenerate MFA Token before signing back in.",
					  "citedChunkIds": [%d, 999999]
					}
					""".formatted(chunkId));

		String customer = testUsers.bearer(Role.CUSTOMER);
		MvcTestResult askResult = mvc.post()
			.uri("/api/v1/ai/ask")
			.header(HttpHeaders.AUTHORIZATION, customer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("question", "How do I reset my Campus VPN MFA token?")))
			.exchange();

		assertThat(askResult).hasStatusOk();
		JsonNode askJson = body(askResult);
		assertThat(askJson.get("answered").asBoolean()).isTrue();
		assertThat(askJson.get("provider").asString()).isEqualTo("gemini");
		assertThat(askJson.get("semanticMode").asBoolean()).isTrue();
		assertThat(askJson.get("answer").asString()).contains("Security Portal");
		assertThat(askJson.get("citations")).hasSize(1);
		assertThat(askJson.get("citations").get(0).get("documentId").asLong()).isEqualTo(docId);
		assertThat(askJson.get("citations").get(0).get("documentTitle").asString()).isEqualTo("Campus VPN Guide");
		assertThat(askJson.get("citations").get(0).get("sectionTitle").asString()).isEqualTo("MFA Token Reset");

		// Gemini upstream outage returns 503 AI_UNAVAILABLE cleanly
		when(geminiClient.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenThrow(new AiUnavailableException("The Gemini AI service is temporarily rate-limited."));

		MvcTestResult outageResult = mvc.post()
			.uri("/api/v1/ai/ask")
			.header(HttpHeaders.AUTHORIZATION, customer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(Map.of("question", "How do I reset my Campus VPN MFA token?")))
			.exchange();

		assertThat(outageResult).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(body(outageResult).get("code").asString()).isEqualTo("AI_UNAVAILABLE");
	}

	private JsonNode body(MvcTestResult result) {
		return json.readTree(result.getResponse().getContentAsByteArray());
	}

	private static float[] basisVector(int index) {
		float[] vec = new float[768];
		vec[index] = 1.0f;
		return vec;
	}

}
