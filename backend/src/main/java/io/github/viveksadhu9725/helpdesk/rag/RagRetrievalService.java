package io.github.viveksadhu9725.helpdesk.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Retrieves relevant active knowledge base chunks via pgvector cosine similarity, PostgreSQL
 * keyword search, and Reciprocal Rank Fusion (RRF) hybrid search, and maps verified citations.
 */
@Service
public class RagRetrievalService {

	private static final Logger log = LoggerFactory.getLogger(RagRetrievalService.class);

	private final EmbeddingProvider embeddingProvider;

	private final KnowledgeBaseStore store;

	private final CitationMapper citationMapper;

	private final RagProperties properties;

	public RagRetrievalService(EmbeddingProvider embeddingProvider, KnowledgeBaseStore store,
			CitationMapper citationMapper, RagProperties properties) {
		this.embeddingProvider = embeddingProvider;
		this.store = store;
		this.citationMapper = citationMapper;
		this.properties = properties;
	}

	@Transactional(readOnly = true)
	public List<RetrievedChunk> vectorSearch(String query) {
		return vectorSearch(query, properties.topK(), properties.minScore());
	}

	@Transactional(readOnly = true)
	public List<RetrievedChunk> vectorSearch(String query, int topK, double minScore) {
		validateTopK(topK);
		validateMinScore(minScore);
		if (query == null || query.isBlank()) {
			return List.of();
		}
		assertCompatibleDimensions();
		String providerKey = activeProviderKey();
		String modelId = embeddingProvider.modelId();
		float[] queryVector = embeddingProvider.embedQuery(query);
		return store.findSimilarChunks(queryVector, providerKey, modelId, properties.embeddingDim(), topK, minScore);
	}

	@Transactional(readOnly = true)
	public List<RetrievedChunk> keywordSearch(String query) {
		return keywordSearch(query, properties.topK());
	}

	@Transactional(readOnly = true)
	public List<RetrievedChunk> keywordSearch(String query, int topK) {
		validateTopK(topK);
		if (query == null || query.isBlank()) {
			return List.of();
		}
		return store.findKeywordMatches(query, topK);
	}

	@Transactional(readOnly = true)
	public List<RetrievedChunk> hybridSearch(String query) {
		return hybridSearch(query, properties.topK(), properties.minScore());
	}

	/**
	 * Combines pgvector cosine similarity search (filtered by {@code minScore}) and PostgreSQL
	 * keyword full-text search using Reciprocal Rank Fusion (RRF):
	 * {@code score(c) = 1 / (k + vectorRank(c)) + 1 / (k + keywordRank(c))}.
	 *
	 * <p>When strict AND keyword matching returns fewer than {@code candidateLimit} hits for a
	 * natural-language question, relaxed OR tokenized full-text matching fills remaining keyword
	 * candidate slots. Deduplicates strictly by {@code chunkId}, restricts results to active
	 * documents, and caps at {@code topK}.
	 */
	@Transactional(readOnly = true)
	public List<RetrievedChunk> hybridSearch(String query, int topK, double minScore) {
		validateTopK(topK);
		validateMinScore(minScore);
		if (query == null || query.isBlank()) {
			return List.of();
		}
		assertCompatibleDimensions();
		String providerKey = activeProviderKey();
		String modelId = embeddingProvider.modelId();
		long incompatibleDocs = store.countActiveDocumentsWithIncompatibleEmbeddings(
				providerKey, modelId, properties.embeddingDim());
		if (incompatibleDocs > 0) {
			log.warn(
					"Skipping {} active knowledge base document(s) indexed under a different embedding model/provider; "
							+ "explicit re-indexing is required for {}/{} ({} dims).",
					incompatibleDocs, providerKey, modelId, properties.embeddingDim());
		}

		float[] queryVector = embeddingProvider.embedQuery(query);
		int candidateLimit = Math.min(100, Math.max(topK * 2, topK));

		List<RetrievedChunk> vectorHits = store.findSimilarChunks(
				queryVector, providerKey, modelId, properties.embeddingDim(), candidateLimit, minScore);
		List<RetrievedChunk> strictKeywordHits = store.findKeywordMatchesWithSimilarity(
				query, queryVector, providerKey, modelId, properties.embeddingDim(), candidateLimit);

		List<RetrievedChunk> keywordHits = strictKeywordHits;
		if (strictKeywordHits.size() < candidateLimit) {
			List<RetrievedChunk> relaxedHits = store.findRelaxedKeywordMatchesWithSimilarity(
					query, queryVector, providerKey, modelId, properties.embeddingDim(), candidateLimit);
			keywordHits = mergeUniqueByChunkId(strictKeywordHits, relaxedHits, candidateLimit);
		}

		return fuseReciprocalRank(vectorHits, keywordHits, topK, properties.rrfK());
	}

	@Transactional(readOnly = true)
	public RetrievalResult retrieveWithCitations(String query) {
		return retrieveWithCitations(query, properties.topK(), properties.minScore());
	}

	@Transactional(readOnly = true)
	public RetrievalResult retrieveWithCitations(String query, int topK, double minScore) {
		List<RetrievedChunk> chunks = hybridSearch(query, topK, minScore);
		List<Citation> citations = citationMapper.toCitations(chunks);
		return new RetrievalResult(chunks, citations);
	}

	List<RetrievedChunk> fuseReciprocalRank(List<RetrievedChunk> vectorHits, List<RetrievedChunk> keywordHits,
			int topK, int rrfK) {
		Map<Long, FusedCandidate> merged = new LinkedHashMap<>();

		for (int i = 0; i < vectorHits.size(); i++) {
			RetrievedChunk hit = vectorHits.get(i);
			double rrf = 1.0 / (rrfK + (i + 1));
			merged.compute(hit.chunkId(), (id, existing) -> {
				if (existing == null) {
					return new FusedCandidate(hit, hit.similarityScore(), 0.0, rrf);
				}
				return existing.addVector(hit.similarityScore(), rrf);
			});
		}

		for (int i = 0; i < keywordHits.size(); i++) {
			RetrievedChunk hit = keywordHits.get(i);
			double rrf = 1.0 / (rrfK + (i + 1));
			merged.compute(hit.chunkId(), (id, existing) -> {
				if (existing == null) {
					return new FusedCandidate(hit, hit.similarityScore(), hit.keywordScore(), rrf);
				}
				return existing.addKeyword(hit.similarityScore(), hit.keywordScore(), rrf);
			});
		}

		return merged.values()
			.stream()
			.map(FusedCandidate::toRetrievedChunk)
			.sorted(Comparator.comparingDouble(RetrievedChunk::combinedScore)
				.reversed()
				.thenComparing(Comparator.comparingDouble(RetrievedChunk::similarityScore).reversed())
				.thenComparing(Comparator.comparingDouble(RetrievedChunk::keywordScore).reversed())
				.thenComparingLong(RetrievedChunk::chunkId))
			.limit(topK)
			.toList();
	}

	private static List<RetrievedChunk> mergeUniqueByChunkId(List<RetrievedChunk> primary,
			List<RetrievedChunk> secondary, int limit) {
		if (secondary.isEmpty()) {
			return primary;
		}
		Set<Long> seen = new LinkedHashSet<>();
		List<RetrievedChunk> combined = new ArrayList<>(Math.min(limit, primary.size() + secondary.size()));
		for (RetrievedChunk hit : primary) {
			if (seen.add(hit.chunkId())) {
				combined.add(hit);
			}
		}
		for (RetrievedChunk hit : secondary) {
			if (combined.size() >= limit) {
				break;
			}
			if (seen.add(hit.chunkId())) {
				combined.add(hit);
			}
		}
		return List.copyOf(combined);
	}

	private void assertCompatibleDimensions() {
		if (embeddingProvider.dimensions() != properties.embeddingDim()) {
			throw new IllegalStateException("Embedding provider dimension (" + embeddingProvider.dimensions()
					+ ") does not match configured EMBEDDING_DIM (" + properties.embeddingDim() + ").");
		}
	}

	private String activeProviderKey() {
		return embeddingProvider.providerType().name().toLowerCase(Locale.ROOT);
	}

	private static void validateTopK(int topK) {
		if (topK <= 0 || topK > 100) {
			throw new IllegalArgumentException("topK must be between 1 and 100.");
		}
	}

	private static void validateMinScore(double minScore) {
		if (Double.isNaN(minScore) || minScore < 0.0 || minScore > 1.0) {
			throw new IllegalArgumentException("minScore must be between 0.0 and 1.0.");
		}
	}

	private record FusedCandidate(
			RetrievedChunk base,
			double similarityScore,
			double keywordScore,
			double rrfScore) {

		FusedCandidate addVector(double newSimilarity, double rrfDelta) {
			return new FusedCandidate(base, Math.max(similarityScore, newSimilarity), keywordScore, rrfScore + rrfDelta);
		}

		FusedCandidate addKeyword(double newSimilarity, double newKeywordScore, double rrfDelta) {
			return new FusedCandidate(base, Math.max(similarityScore, newSimilarity),
					Math.max(keywordScore, newKeywordScore), rrfScore + rrfDelta);
		}

		RetrievedChunk toRetrievedChunk() {
			return new RetrievedChunk(
					base.chunkId(),
					base.documentId(),
					base.documentTitle(),
					base.sourceType(),
					base.chunkIndex(),
					base.sectionTitle(),
					base.content(),
					similarityScore,
					keywordScore,
					rrfScore);
		}

	}

}
