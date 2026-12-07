package io.github.viveksadhu9725.helpdesk.rag.dto;

import java.time.Instant;
import java.util.List;

import io.github.viveksadhu9725.helpdesk.rag.KbChunkPreview;
import io.github.viveksadhu9725.helpdesk.rag.KbSourceType;
import io.swagger.v3.oas.annotations.media.Schema;

/** Detailed knowledge base document view for administrators, including indexed chunk previews. */
public record KbDocumentDetailResponse(
		long id,
		String title,
		KbSourceType sourceType,
		@Schema(nullable = true) String fileName,
		@Schema(nullable = true) String contentType,
		@Schema(nullable = true) KbDocumentResponse.CategorySummary category,
		boolean active,
		int chunkCount,
		@Schema(nullable = true) Long createdBy,
		Instant createdAt,
		Instant updatedAt,
		List<KbChunkPreview> chunks) {
}
