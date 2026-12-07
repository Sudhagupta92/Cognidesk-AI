package io.github.viveksadhu9725.helpdesk.rag;

import java.net.URI;
import java.util.Set;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.github.viveksadhu9725.helpdesk.common.security.CurrentUser;
import io.github.viveksadhu9725.helpdesk.common.web.PageRequests;
import io.github.viveksadhu9725.helpdesk.common.web.PageResponse;
import io.github.viveksadhu9725.helpdesk.rag.dto.KbDocumentDetailResponse;
import io.github.viveksadhu9725.helpdesk.rag.dto.KbDocumentResponse;
import io.github.viveksadhu9725.helpdesk.rag.dto.UpdateKbDocumentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * Admin-only Knowledge Base document ingestion and lifecycle APIs. Protected both by URL rules in
 * {@code SecurityConfig} and {@code @PreAuthorize("hasRole('ADMIN')")} here.
 */
@RestController
@RequestMapping("/api/v1/kb/documents")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Knowledge Base", description = "Admin only: upload, inspect, toggle and delete knowledge base documents")
@ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token (UNAUTHORIZED)",
		content = @Content(mediaType = KnowledgeBaseController.PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "The caller is not, or no longer, an active admin (FORBIDDEN)",
		content = @Content(mediaType = KnowledgeBaseController.PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
public class KnowledgeBaseController {

	static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

	static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "updatedAt", "title", "sourceType", "chunkCount",
			"active");

	static final Sort DEFAULT_SORT = Sort.by(Direction.DESC, "createdAt");

	private final KnowledgeBaseService knowledgeBaseService;

	public KnowledgeBaseController(KnowledgeBaseService knowledgeBaseService) {
		this.knowledgeBaseService = knowledgeBaseService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(summary = "Upload and index a knowledge base document (admin)",
			description = "Accepts .pdf, .txt, or .md files, chunks text, computes embeddings, and stores chunks in pgvector.")
	@ApiResponse(responseCode = "201", description = "Document indexed; Location points to the document")
	@ApiResponse(responseCode = "400", description = "Invalid file, empty content or invalid fields (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "Document with identical content already exists (CONFLICT)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "503", description = "Configured embedding provider unavailable (AI_UNAVAILABLE)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public ResponseEntity<KbDocumentResponse> upload(
			@RequestParam("file") MultipartFile file,
			@RequestParam(required = false) @Size(max = 200, message = "Title must be at most 200 characters long.") String title,
			@RequestParam(required = false) Long categoryId,
			@RequestParam(defaultValue = "true") boolean active,
			@AuthenticationPrincipal Jwt jwt) {
		KbDocumentResponse created = knowledgeBaseService.upload(CurrentUser.id(jwt), file, title, categoryId, active);
		return ResponseEntity.created(URI.create("/api/v1/kb/documents/" + created.id())).body(created);
	}

	@GetMapping
	@Operation(summary = "List knowledge base documents (admin)")
	@ApiResponse(responseCode = "200", description = "One page of knowledge base documents")
	@ApiResponse(responseCode = "400", description = "Invalid filter, page, size or sort (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public PageResponse<KbDocumentResponse> list(
			@RequestParam(required = false) Boolean active,
			@RequestParam(required = false) Long categoryId,
			@RequestParam(required = false) KbSourceType sourceType,
			@RequestParam(required = false) @Size(max = 100, message = "Search text must be at most 100 characters long.") String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + PageRequests.DEFAULT_SIZE) int size,
			@RequestParam(required = false) String sort,
			@AuthenticationPrincipal Jwt jwt) {
		return knowledgeBaseService.list(
				CurrentUser.id(jwt),
				active,
				categoryId,
				sourceType,
				q,
				PageRequests.of(page, size, sort, SORTABLE_FIELDS, DEFAULT_SORT));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get knowledge base document details and extracted chunks (admin)")
	@ApiResponse(responseCode = "200", description = "The document and its chunk previews")
	@ApiResponse(responseCode = "404", description = "No such document (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public KbDocumentDetailResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		return knowledgeBaseService.get(CurrentUser.id(jwt), id);
	}

	@PatchMapping("/{id}")
	@Operation(summary = "Activate or deactivate a knowledge base document (admin)")
	@ApiResponse(responseCode = "200", description = "The updated document")
	@ApiResponse(responseCode = "400", description = "Invalid request body (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such document (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public KbDocumentResponse update(@PathVariable long id, @Valid @RequestBody UpdateKbDocumentRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		return knowledgeBaseService.update(CurrentUser.id(jwt), id, request);
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Delete a knowledge base document and its chunks (admin)")
	@ApiResponse(responseCode = "204", description = "Deleted")
	@ApiResponse(responseCode = "404", description = "No such document (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public ResponseEntity<Void> delete(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		knowledgeBaseService.delete(CurrentUser.id(jwt), id);
		return ResponseEntity.noContent().build();
	}

}
