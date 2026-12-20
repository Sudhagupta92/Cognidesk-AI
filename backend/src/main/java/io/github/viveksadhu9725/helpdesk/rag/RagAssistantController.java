package io.github.viveksadhu9725.helpdesk.rag;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.viveksadhu9725.helpdesk.common.security.CurrentUser;
import io.github.viveksadhu9725.helpdesk.rag.dto.AskQuestionRequest;
import io.github.viveksadhu9725.helpdesk.rag.dto.AskQuestionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Authenticated AI Support Assistant endpoint returning grounded answers with verified knowledge
 * base citations.
 */
@RestController
@RequestMapping("/api/v1/ai")
@Tag(name = "AI Assistant", description = "Ask knowledge-base-grounded support questions with verified citations")
@ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token (UNAUTHORIZED)",
		content = @Content(mediaType = RagAssistantController.PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
public class RagAssistantController {

	static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

	private final RagAssistantService ragAssistantService;

	public RagAssistantController(RagAssistantService ragAssistantService) {
		this.ragAssistantService = ragAssistantService;
	}

	@PostMapping("/ask")
	@PreAuthorize("hasAnyRole('CUSTOMER', 'AGENT', 'ADMIN')")
	@Operation(summary = "Ask the RAG support assistant",
			description = "Retrieves relevant active knowledge base chunks and returns an answer grounded strictly in them with verified citations.")
	@ApiResponse(responseCode = "200", description = "Grounded answer (or clear notice if context is insufficient)")
	@ApiResponse(responseCode = "400", description = "Invalid question (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "403", description = "Account disabled (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "503", description = "Configured AI provider unavailable (AI_UNAVAILABLE)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public AskQuestionResponse ask(@Valid @RequestBody AskQuestionRequest request, @AuthenticationPrincipal Jwt jwt) {
		return ragAssistantService.ask(CurrentUser.id(jwt), request);
	}

}
