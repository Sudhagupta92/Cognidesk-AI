package io.github.viveksadhu9725.helpdesk.rag.dto;

import java.util.List;

import io.github.viveksadhu9725.helpdesk.rag.Citation;
import io.swagger.v3.oas.annotations.media.Schema;

/** Grounded RAG assistant response backed strictly by retrieved knowledge base chunks. */
public record AskQuestionResponse(
		String question,
		String answer,
		boolean answered,
		@Schema(example = "fake") String provider,
		boolean semanticMode,
		List<Citation> citations) {

	public AskQuestionResponse {
		citations = citations == null ? List.of() : List.copyOf(citations);
	}

}
