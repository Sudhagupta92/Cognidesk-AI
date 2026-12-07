package io.github.viveksadhu9725.helpdesk.rag;

/**
 * Extension placeholder for semantic embedding providers ({@code gemini}, {@code ollama}).
 *
 * <p>Allows the Spring application context to wire {@link EmbeddingProvider} cleanly based on
 * {@code helpdesk.rag.provider} while ensuring external/paid API calls are not executed until
 * those providers are explicitly implemented and enabled.
 */
public class UnconfiguredSemanticEmbeddingProvider implements EmbeddingProvider {

	private final RagProviderType providerType;

	private final int dimensions;

	public UnconfiguredSemanticEmbeddingProvider(RagProviderType providerType, int dimensions) {
		if (providerType == RagProviderType.FAKE) {
			throw new IllegalArgumentException("FAKE provider must use DeterministicFakeEmbeddingProvider.");
		}
		if (dimensions <= 0) {
			throw new IllegalArgumentException("Embedding dimension must be positive.");
		}
		this.providerType = providerType;
		this.dimensions = dimensions;
	}

	@Override
	public RagProviderType providerType() {
		return providerType;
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
		throw new AiUnavailableException("Semantic embedding provider '" + providerType.name().toLowerCase()
				+ "' is not enabled yet. Set LLM_PROVIDER=fake for local retrieval or integrate the provider client.");
	}

}
