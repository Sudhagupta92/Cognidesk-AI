package io.github.viveksadhu9725.helpdesk.rag;

import java.time.Instant;

/** Metadata for a stored knowledge base document in {@code ai.kb_documents}. */
public record KbDocument(
		long id,
		String title,
		KbSourceType sourceType,
		String fileName,
		String contentType,
		Long categoryId,
		String checksumSha256,
		boolean active,
		int chunkCount,
		Long createdBy,
		Instant createdAt,
		Instant updatedAt,
		String embeddingProvider,
		String embeddingModel,
		Integer embeddingDim) {

	public KbDocument(
			long id,
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			Long categoryId,
			String checksumSha256,
			boolean active,
			int chunkCount,
			Long createdBy,
			Instant createdAt,
			Instant updatedAt) {
		this(id, title, sourceType, fileName, contentType, categoryId, checksumSha256, active, chunkCount, createdBy,
				createdAt, updatedAt, null, null, null);
	}

}
