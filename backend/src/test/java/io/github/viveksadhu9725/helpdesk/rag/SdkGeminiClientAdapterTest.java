package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.genai.Client;
import com.google.genai.Models;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.ContentEmbedding;
import com.google.genai.types.EmbedContentConfig;
import com.google.genai.types.EmbedContentResponse;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;

class SdkGeminiClientAdapterTest {

	@Test
	void failsSafelyWithoutCallingNetworkWhenApiKeyMissing() {
		var adapter = new SdkGeminiClientAdapter(GeminiProperties.withDefaults());

		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> adapter.embedTexts("gemini-embedding-2", List.of("hello"),
					EmbeddingProvider.TaskType.QUERY, 768))
			.withMessageContaining("GEMINI_API_KEY");

		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> adapter.generateStructuredJson("gemini-3.5-flash-lite", "sys", "user",
					Schema.builder().type(Type.Known.OBJECT).build(), 0.1, 256))
			.withMessageContaining("GEMINI_API_KEY");
	}

	@Test
	void preparesTaskInstructionPrefixesOnlyForGeminiEmbedding2() {
		assertThat(SdkGeminiClientAdapter.prepareEmbeddingInputs("gemini-embedding-2", List.of("reset password"),
				EmbeddingProvider.TaskType.QUERY))
			.containsExactly("task: question answering | query: reset password");

		assertThat(SdkGeminiClientAdapter.prepareEmbeddingInputs("gemini-embedding-2", List.of("chunk text"),
				EmbeddingProvider.TaskType.DOCUMENT))
			.containsExactly("title: none | text: chunk text");

		assertThat(SdkGeminiClientAdapter.prepareEmbeddingInputs("gemini-embedding-001", List.of("chunk text"),
				EmbeddingProvider.TaskType.DOCUMENT))
			.containsExactly("chunk text");
	}

	@Test
	void mapsRateLimitsTimeoutsAndSdkFailuresToAiUnavailableException() throws Exception {
		Client mockClient = mock(Client.class);
		Models mockModels = mock(Models.class);
		setModelsField(mockClient, mockModels);

		var props = new GeminiProperties("dummy-test-key", "gemini-3.5-flash-lite", "gemini-embedding-2", 5000, 0.1,
				512);
		var adapter = new SdkGeminiClientAdapter(props, mockClient);

		when(mockModels.generateContent(eq("gemini-3.5-flash-lite"), eq("prompt"), any(GenerateContentConfig.class)))
			.thenThrow(new ApiException(429, "RESOURCE_EXHAUSTED", "Quota exceeded"));

		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> adapter.generateStructuredJson("gemini-3.5-flash-lite", "sys", "prompt",
					GeminiGroundedAnswerGenerator.RESPONSE_SCHEMA, 0.1, 512))
			.withMessageContaining("rate-limited");

		when(mockModels.embedContent(eq("gemini-embedding-2"), anyListWith("title: none | text: doc"),
				any(EmbedContentConfig.class)))
			.thenThrow(new GenAiIOException("timed out"));

		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> adapter.embedTexts("gemini-embedding-2", List.of("doc"),
					EmbeddingProvider.TaskType.DOCUMENT, 768))
			.withMessageContaining("Unable to reach");
	}

	@Test
	void parsesEmbeddingsAndTextFromMockedSdkResponses() throws Exception {
		Client mockClient = mock(Client.class);
		Models mockModels = mock(Models.class);
		setModelsField(mockClient, mockModels);

		var props = new GeminiProperties("dummy-test-key", "gemini-3.5-flash-lite", "gemini-embedding-2", 5000, 0.1,
				512);
		var adapter = new SdkGeminiClientAdapter(props, mockClient);

		EmbedContentResponse embedResp = EmbedContentResponse.builder()
			.embeddings(List.of(ContentEmbedding.builder().values(List.of(0.3f, 0.4f)).build()))
			.build();
		when(mockModels.embedContent(eq("gemini-embedding-2"), eq(List.of("task: question answering | query: vpn")),
				any(EmbedContentConfig.class)))
			.thenReturn(embedResp);

		List<float[]> vectors = adapter.embedTexts("gemini-embedding-2", List.of("vpn"),
				EmbeddingProvider.TaskType.QUERY, 2);
		assertThat(vectors).hasSize(1);
		assertThat(vectors.get(0)).containsExactly(0.3f, 0.4f);

		GenerateContentResponse genResp = mock(GenerateContentResponse.class);
		when(genResp.text()).thenReturn("{\"answered\":true,\"answer\":\"ok\",\"citedChunkIds\":[1]}");
		when(mockModels.generateContent(eq("gemini-3.5-flash-lite"), eq("hello"), any(GenerateContentConfig.class)))
			.thenReturn(genResp);

		String json = adapter.generateStructuredJson("gemini-3.5-flash-lite", "sys", "hello",
				GeminiGroundedAnswerGenerator.RESPONSE_SCHEMA, 0.1, 512);
		assertThat(json).contains("\"answered\":true");
	}

	private static List<String> anyListWith(String value) {
		return eq(List.of(value));
	}

	private static void setModelsField(Client client, Models models) throws Exception {
		Field field = Client.class.getField("models");
		field.setAccessible(true);
		field.set(client, models);
	}

}
