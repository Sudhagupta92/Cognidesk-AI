package io.github.viveksadhu9725.helpdesk.rag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Maps retrieved database chunks into verified {@link Citation} DTOs.
 *
 * <p>Citations may only originate from chunks actually retrieved from PostgreSQL during the query,
 * preventing invented or unverified source references.
 */
@Component
public class CitationMapper {

	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private final int excerptMaxLength;

	@Autowired
	public CitationMapper(RagProperties properties) {
		this(properties.excerptMaxLength());
	}

	public CitationMapper(int excerptMaxLength) {
		if (excerptMaxLength < 20) {
			throw new IllegalArgumentException("excerptMaxLength must be at least 20.");
		}
		this.excerptMaxLength = excerptMaxLength;
	}

	/** Converts retrieved DB chunks into deduplicated verified citations in ranked order. */
	public List<Citation> toCitations(List<RetrievedChunk> retrievedChunks) {
		if (retrievedChunks == null || retrievedChunks.isEmpty()) {
			return List.of();
		}
		Set<Long> seenChunkIds = new HashSet<>();
		List<Citation> citations = new ArrayList<>(retrievedChunks.size());
		for (RetrievedChunk chunk : retrievedChunks) {
			if (chunk == null || !seenChunkIds.add(chunk.chunkId())) {
				continue;
			}
			citations.add(toCitation(chunk));
		}
		return List.copyOf(citations);
	}

	/**
	 * Filters cited chunk IDs (for example reported by an LLM) strictly against the database-backed
	 * {@code retrievedChunks} list, discarding any unknown or unretrieved references.
	 */
	public List<Citation> verifyCitedChunks(List<RetrievedChunk> retrievedChunks, Collection<Long> citedChunkIds) {
		if (retrievedChunks == null || retrievedChunks.isEmpty() || citedChunkIds == null || citedChunkIds.isEmpty()) {
			return List.of();
		}
		Map<Long, RetrievedChunk> byChunkId = new LinkedHashMap<>();
		for (RetrievedChunk chunk : retrievedChunks) {
			if (chunk != null) {
				byChunkId.putIfAbsent(chunk.chunkId(), chunk);
			}
		}
		Set<Long> emitted = new HashSet<>();
		List<Citation> verified = new ArrayList<>();
		for (Long citedId : citedChunkIds) {
			if (citedId == null || !emitted.add(citedId)) {
				continue;
			}
			RetrievedChunk match = byChunkId.get(citedId);
			if (match != null) {
				verified.add(toCitation(match));
			}
		}
		return List.copyOf(verified);
	}

	public Citation toCitation(RetrievedChunk chunk) {
		if (chunk == null) {
			throw new IllegalArgumentException("RetrievedChunk must not be null.");
		}
		return new Citation(
				chunk.documentId(),
				chunk.documentTitle(),
				chunk.sectionTitle() == null ? "" : chunk.sectionTitle(),
				chunk.chunkIndex(),
				buildExcerpt(chunk.content()),
				chunk.similarityScore());
	}

	String buildExcerpt(String content) {
		if (content == null || content.isBlank()) {
			return "";
		}
		String singleLine = WHITESPACE.matcher(content).replaceAll(" ").strip();
		if (singleLine.length() <= excerptMaxLength) {
			return singleLine;
		}
		int maxCut = Math.max(1, excerptMaxLength - 3);
		int lastSpace = singleLine.lastIndexOf(' ', maxCut);
		int cut = lastSpace >= maxCut / 2 ? lastSpace : maxCut;
		return singleLine.substring(0, cut).strip() + "...";
	}

}
