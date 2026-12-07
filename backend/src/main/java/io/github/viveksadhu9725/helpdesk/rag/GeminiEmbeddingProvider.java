package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;
import java.util.Objects;

/**
 * Production semantic {@link EmbeddingProvider} backed by the Gemini API
 * ({@code gemini-embedding-2} / {@code gemini-embedding-001}) producing unit-normalized vectors
 * matching the configured {@code pgvector} dimensionality.
 */
public class GeminiEmbeddingProvider implements EmbeddingProvider {

	private final GeminiClientAdapter client;

	private final GeminiProperties geminiProperties;

	private final int dimensions;

	public GeminiEmbeddingProvider(GeminiClientAdapter client, GeminiProperties geminiProperties, int dimensions) {
		this.client = Objects.requireNonNull(client, "GeminiClientAdapter must not be null.");
		this.geminiProperties = Objects.requireNonNull(geminiProperties, "GeminiProperties must not be null.");
		if (dimensions <= 0) {
			throw new IllegalArgumentException("Embedding dimension must be positive.");
		}
		this.dimensions = dimensions;
	}

	@Override
	public RagProviderType providerType() {
		return RagProviderType.GEMINI;
	}

	@Override
	public String modelId() {
		return geminiProperties.embedModel();
	}

	@Override
	public int dimensions() {
		return dimensions;
	}

	@Override
	public boolean isSemantic() {
		return true;
	}

	@Override
	public float[] embed(String text, TaskType taskType) {
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException("Text to embed must not be blank.");
		}
		return embedAll(List.of(text), taskType).get(0);
	}

	@Override
	public List<float[]> embedAll(List<String> texts, TaskType taskType) {
		if (texts == null || texts.isEmpty()) {
			return List.of();
		}
		if (taskType == null) {
			throw new IllegalArgumentException("Embedding TaskType must not be null.");
		}
		List<String> cleaned = texts.stream()
			.map(item -> {
				if (item == null || item.isBlank()) {
					throw new IllegalArgumentException("Text to embed must not be blank.");
				}
				return item.strip();
			})
			.toList();

		List<float[]> rawVectors = client.embedTexts(geminiProperties.embedModel(), cleaned, taskType, dimensions);
		if (rawVectors == null || rawVectors.size() != cleaned.size()) {
			throw new AiUnavailableException("The Gemini embedding service returned an incomplete set of vectors.");
		}

		return rawVectors.stream()
			.map(vector -> {
				try {
					return VectorSql.l2Normalize(vector, dimensions);
				}
				catch (IllegalArgumentException | IllegalStateException ex) {
					throw new AiUnavailableException(
							"The Gemini embedding service returned an invalid embedding vector: " + ex.getMessage());
				}
			})
			.toList();
	}

}
