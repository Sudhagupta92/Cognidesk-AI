package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;

/**
 * Abstraction for turning documents and search queries into fixed-length embedding vectors.
 *
 * <p>Implementations include a deterministic local hashing provider ({@code fake}, for offline
 * development and tests) and reserved extension points for semantic providers ({@code gemini},
 * {@code ollama}).
 */
public interface EmbeddingProvider {

	enum TaskType {
		DOCUMENT, QUERY
	}

	RagProviderType providerType();

	/** Identifier of the model producing embeddings (persisted per document to isolate vector spaces). */
	default String modelId() {
		return providerType().name().toLowerCase(java.util.Locale.ROOT);
	}

	int dimensions();

	/**
	 * {@code true} only for real semantic embedding models (Gemini, Ollama). Deterministic test/dev
	 * providers return {@code false} and must never be misrepresented as semantic search.
	 */
	boolean isSemantic();

	default float[] embed(String text) {
		return embed(text, TaskType.DOCUMENT);
	}

	default float[] embedDocument(String text) {
		return embed(text, TaskType.DOCUMENT);
	}

	default float[] embedQuery(String text) {
		return embed(text, TaskType.QUERY);
	}

	float[] embed(String text, TaskType taskType);

	default List<float[]> embedAll(List<String> texts, TaskType taskType) {
		return texts.stream().map(text -> embed(text, taskType)).toList();
	}

}
