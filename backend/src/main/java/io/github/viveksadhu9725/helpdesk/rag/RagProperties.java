package io.github.viveksadhu9725.helpdesk.rag;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * Configuration properties for RAG chunking, embeddings, and retrieval, bound from
 * {@code helpdesk.rag.*}. Checked when bound so invalid settings fail cleanly at startup.
 *
 * @param provider configured provider ({@code fake}, {@code gemini}, or {@code ollama})
 * @param embeddingDim embedding vector dimension (must match the pgvector column; default {@code 768})
 * @param chunkSize target maximum characters per chunk
 * @param chunkOverlap overlapping characters carried between consecutive chunks in a section
 * @param topK default maximum number of chunks returned by retrieval ({@code RAG_TOP_K})
 * @param minScore minimum cosine similarity threshold for vector retrieval ({@code RAG_MIN_SCORE})
 * @param rrfK Reciprocal Rank Fusion smoothing constant {@code k} (default {@code 60})
 * @param excerptMaxLength maximum characters included in citation excerpts
 * @param maxFileSizeBytes maximum accepted knowledge base upload size in bytes (default 5 MiB)
 */
@ConfigurationProperties("helpdesk.rag")
public record RagProperties(String provider, int embeddingDim, int chunkSize, int chunkOverlap, int topK,
		double minScore, int rrfK, int excerptMaxLength, long maxFileSizeBytes) {

	public static final long DEFAULT_MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

	public RagProperties(String provider, int embeddingDim, int chunkSize, int chunkOverlap, int topK,
			double minScore, int rrfK, int excerptMaxLength) {
		this(provider, embeddingDim, chunkSize, chunkOverlap, topK, minScore, rrfK, excerptMaxLength,
				DEFAULT_MAX_FILE_SIZE_BYTES);
	}

	@ConstructorBinding
	public RagProperties {
		RagProviderType parsed = RagProviderType.fromConfig(provider);
		provider = parsed.name().toLowerCase(java.util.Locale.ROOT);
		if (embeddingDim <= 0 || embeddingDim > 4096) {
			throw new IllegalArgumentException("EMBEDDING_DIM must be between 1 and 4096.");
		}
		if (chunkSize <= 0) {
			throw new IllegalArgumentException("helpdesk.rag.chunk-size must be positive.");
		}
		if (chunkOverlap < 0 || chunkOverlap >= chunkSize) {
			throw new IllegalArgumentException(
					"helpdesk.rag.chunk-overlap must be >= 0 and strictly less than chunk-size.");
		}
		if (topK <= 0 || topK > 100) {
			throw new IllegalArgumentException("RAG_TOP_K must be between 1 and 100.");
		}
		if (Double.isNaN(minScore) || minScore < 0.0 || minScore > 1.0) {
			throw new IllegalArgumentException("RAG_MIN_SCORE must be between 0.0 and 1.0.");
		}
		if (rrfK <= 0) {
			throw new IllegalArgumentException("helpdesk.rag.rrf-k must be positive.");
		}
		if (excerptMaxLength < 20) {
			throw new IllegalArgumentException("helpdesk.rag.excerpt-max-length must be at least 20.");
		}
		if (maxFileSizeBytes <= 0) {
			throw new IllegalArgumentException("helpdesk.rag.max-file-size-bytes must be positive.");
		}
	}

	public RagProviderType providerType() {
		return RagProviderType.fromConfig(provider);
	}

}
