package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

class GeminiEmbeddingProviderTest {

	@Test
	void generates768NormalizedEmbeddingsForDocumentsAndQueries() {
		GeminiClientAdapter client = mock(GeminiClientAdapter.class);
		var props = new GeminiProperties("test-key", "gemini-3.5-flash-lite", "gemini-embedding-2");
		var provider = new GeminiEmbeddingProvider(client, props, 768);

		float[] rawDoc = new float[768];
		rawDoc[0] = 3.0f;
		rawDoc[1] = 4.0f; // norm = 5.0 -> normalized should be [0.6, 0.8, 0...]
		float[] rawQuery = new float[768];
		rawQuery[0] = 2.0f;

		when(client.embedTexts(eq("gemini-embedding-2"), eq(List.of("Doc content")),
				eq(EmbeddingProvider.TaskType.DOCUMENT), eq(768)))
			.thenReturn(List.of(rawDoc));
		when(client.embedTexts(eq("gemini-embedding-2"), eq(List.of("Query text")),
				eq(EmbeddingProvider.TaskType.QUERY), eq(768)))
			.thenReturn(List.of(rawQuery));

		float[] docVec = provider.embedDocument("Doc content");
		float[] queryVec = provider.embedQuery("Query text");

		assertThat(provider.providerType()).isEqualTo(RagProviderType.GEMINI);
		assertThat(provider.modelId()).isEqualTo("gemini-embedding-2");
		assertThat(provider.dimensions()).isEqualTo(768);
		assertThat(provider.isSemantic()).isTrue();
		assertThat(docVec).hasSize(768);
		assertThat(docVec[0]).isCloseTo(0.6f, within(1e-5f));
		assertThat(docVec[1]).isCloseTo(0.8f, within(1e-5f));
		assertThat(queryVec[0]).isCloseTo(1.0f, within(1e-5f));
	}

	@Test
	void rejectsWrongDimensionsZeroVectorsAndBlankInputs() {
		GeminiClientAdapter client = mock(GeminiClientAdapter.class);
		var props = new GeminiProperties("test-key", "gemini-3.5-flash-lite", "gemini-embedding-2");
		var provider = new GeminiEmbeddingProvider(client, props, 768);

		assertThatIllegalArgumentException().isThrownBy(() -> provider.embedQuery("   "));

		when(client.embedTexts(anyString(), anyList(), eq(EmbeddingProvider.TaskType.QUERY), anyInt()))
			.thenReturn(List.of(new float[] { 1.0f, 2.0f, 3.0f }));
		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> provider.embedQuery("valid question"));

		float[] zeroVector = new float[768];
		when(client.embedTexts(anyString(), anyList(), eq(EmbeddingProvider.TaskType.QUERY), anyInt()))
			.thenReturn(List.of(zeroVector));
		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> provider.embedQuery("another question"));
	}

}
