package io.github.viveksadhu9725.helpdesk.rag.dto;

import java.time.Instant;

import io.github.viveksadhu9725.helpdesk.rag.KbSourceType;
import io.swagger.v3.oas.annotations.media.Schema;

/** Knowledge base document summary returned to administrators. */
public record KbDocumentResponse(
		long id,
		String title,
		KbSourceType sourceType,
		@Schema(nullable = true) String fileName,
		@Schema(nullable = true) String contentType,
		@Schema(nullable = true) CategorySummary category,
		boolean active,
		int chunkCount,
		@Schema(nullable = true) Long createdBy,
		Instant createdAt,
		Instant updatedAt) {

	public record CategorySummary(long id, String name) {
	}

}
