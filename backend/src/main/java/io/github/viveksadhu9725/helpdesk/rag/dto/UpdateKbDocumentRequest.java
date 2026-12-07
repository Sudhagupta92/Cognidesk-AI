package io.github.viveksadhu9725.helpdesk.rag.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Admin request to activate or deactivate a knowledge base document. */
public record UpdateKbDocumentRequest(
		@Schema(example = "false")
		@NotNull(message = "Active status is required.")
		Boolean active) {
}
