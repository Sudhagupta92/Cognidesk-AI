package io.github.viveksadhu9725.helpdesk.rag;

/**
 * Verified source citation derived strictly from chunks retrieved from PostgreSQL.
 *
 * @param documentId parent {@code ai.kb_documents.id}
 * @param documentTitle parent document title
 * @param sectionTitle section heading or page label ({@code ""} when absent)
 * @param chunkIndex zero-based index of the chunk within the document
 * @param excerpt clean bounded text excerpt from the retrieved chunk
 * @param similarityScore cosine similarity score from {@code pgvector}
 */
public record Citation(
		long documentId,
		String documentTitle,
		String sectionTitle,
		int chunkIndex,
		String excerpt,
		double similarityScore) {
}
