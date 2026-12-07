package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.github.viveksadhu9725.helpdesk.rag.GroundedAnswerGenerator.GeneratedAnswer;
import tools.jackson.databind.json.JsonMapper;

class GeminiGroundedAnswerGeneratorTest {

	private final GeminiProperties props = new GeminiProperties("test-key", "gemini-3.5-flash-lite",
			"gemini-embedding-2");

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void generatesNaturalGroundedAnswerAndFiltersOnlyVerifiedChunkIds() {
		GeminiClientAdapter client = mock(GeminiClientAdapter.class);
		var generator = new GeminiGroundedAnswerGenerator(client, props, jsonMapper);

		var chunk = new RetrievedChunk(42L, 7L, "Campus Wi-Fi Handbook", KbSourceType.MD, 0, "Eduroam Setup",
				"Connect to eduroam using your institutional email and portal password.", 0.89, 0.40, 0.04);

		// Even if an LLM emits an invented chunk ID alongside 42, only retrieved IDs survive.
		when(client.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenReturn("""
					{
					  "answered": true,
					  "answer": "You can connect to the eduroam wireless network by signing in with your institutional email address and portal password.",
					  "citedChunkIds": [42, 99999]
					}
					""");

		GeneratedAnswer result = generator.generate("How do I sign into eduroam?", List.of(chunk));

		assertThat(generator.providerType()).isEqualTo(RagProviderType.GEMINI);
		assertThat(generator.isGenerativeModel()).isTrue();
		assertThat(result.answered()).isTrue();
		assertThat(result.answer()).contains("eduroam");
		assertThat(result.citedChunkIds()).containsExactly(42L);

		ArgumentCaptor<String> systemCaptor = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
		verify(client).generateStructuredJson(anyString(), systemCaptor.capture(), promptCaptor.capture(), any(),
				anyDouble(), anyInt());

		assertThat(systemCaptor.getValue())
			.contains("Answer ONLY using facts explicitly stated in the provided Knowledge Base Context");
		assertThat(promptCaptor.getValue()).contains("CHUNK_ID=42").contains("Campus Wi-Fi Handbook");
	}

	@Test
	void refusesHallucinatedUncitedAnswerAndShortCircuitsEmptyContext() {
		GeminiClientAdapter client = mock(GeminiClientAdapter.class);
		var generator = new GeminiGroundedAnswerGenerator(client, props, jsonMapper);

		GeneratedAnswer emptyResult = generator.generate("Unknown policy?", List.of());
		assertThat(emptyResult.answered()).isFalse();
		assertThat(emptyResult.citedChunkIds()).isEmpty();
		verifyNoInteractions(client);

		var chunk = new RetrievedChunk(15L, 3L, "Parking", KbSourceType.TXT, 0, "",
				"Visitor parking passes cost $5 per day at Lot B.", 0.61, 0.0, 0.01);

		// Hallucinated citedChunkId=888 does not match retrieved chunk 15 => must reject safely.
		when(client.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenReturn("""
					{
					  "answered": true,
					  "answer": "Telescope viewing starts at 9 PM.",
					  "citedChunkIds": [888]
					}
					""");

		GeneratedAnswer ungrounded = generator.generate("When is telescope viewing?", List.of(chunk));
		assertThat(ungrounded.answered()).isFalse();
		assertThat(ungrounded.citedChunkIds()).isEmpty();
		assertThat(ungrounded.answer()).isEqualTo(LocalExtractiveAnswerGenerator.INSUFFICIENT_CONTEXT);
	}

	@Test
	void preservesCleanInsufficientContextMessageAndRejectsInvalidJson() {
		GeminiClientAdapter client = mock(GeminiClientAdapter.class);
		var generator = new GeminiGroundedAnswerGenerator(client, props, jsonMapper);
		var chunk = new RetrievedChunk(15L, 3L, "Parking", KbSourceType.TXT, 0, "",
				"Visitor parking passes cost $5 per day.", 0.61, 0.0, 0.01);

		when(client.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenReturn("""
					```json
					{
					  "answered": false,
					  "answer": "I could not find information about graduate housing stipends in our knowledge base. Please open a support ticket so the housing desk can help.",
					  "citedChunkIds": []
					}
					```
					""");

		GeneratedAnswer cleanDecline = generator.generate("Graduate housing stipend?", List.of(chunk));
		assertThat(cleanDecline.answered()).isFalse();
		assertThat(cleanDecline.answer()).contains("support ticket");
		assertThat(cleanDecline.citedChunkIds()).isEmpty();

		when(client.generateStructuredJson(anyString(), anyString(), anyString(), any(), anyDouble(), anyInt()))
			.thenReturn("not valid json at all");
		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> generator.generate("Graduate housing stipend?", List.of(chunk)));
	}

}
