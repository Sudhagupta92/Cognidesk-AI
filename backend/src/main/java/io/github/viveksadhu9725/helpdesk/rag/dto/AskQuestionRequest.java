package io.github.viveksadhu9725.helpdesk.rag.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Authenticated question submitted to the RAG support assistant. */
public record AskQuestionRequest(
		@Schema(example = "How do I connect to the campus eduroam Wi-Fi?")
		@NotBlank(message = "Question is required.")
		@Size(min = 3, max = 1000, message = "Question must be between 3 and 1000 characters long.")
		String question,

		@Schema(nullable = true, example = "5")
		@Min(value = 1, message = "topK must be at least 1.")
		@Max(value = 20, message = "topK must be at most 20.")
		Integer topK) {

	public AskQuestionRequest {
		question = question == null ? null : question.strip();
	}

	public AskQuestionRequest(String question) {
		this(question, null);
	}

}
