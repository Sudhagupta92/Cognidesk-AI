package io.github.viveksadhu9725.helpdesk.rag;

/**
 * One retrieved database chunk with its parent document metadata and ranking signals.
 */
public record RetrievedChunk(
		long chunkId,
		long documentId,
		String documentTitle,
		KbSourceType sourceType,
		int chunkIndex,
		String sectionTitle,
		String content,
		double similarityScore,
		double keywordScore,
		double combinedScore) {
}
