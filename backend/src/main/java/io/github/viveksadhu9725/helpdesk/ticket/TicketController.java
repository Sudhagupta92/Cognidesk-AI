package io.github.viveksadhu9725.helpdesk.ticket;

import java.net.URI;
import java.util.Set;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.viveksadhu9725.helpdesk.common.security.CurrentUser;
import io.github.viveksadhu9725.helpdesk.common.web.PageRequests;
import io.github.viveksadhu9725.helpdesk.common.web.PageResponse;
import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.github.viveksadhu9725.helpdesk.ticket.dto.CreateTicketRequest;
import io.github.viveksadhu9725.helpdesk.ticket.dto.CreateTicketMessageRequest;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketResponse;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketMessageResponse;
import io.github.viveksadhu9725.helpdesk.ticket.dto.UpdateTicketRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * Support tickets: customers create and inspect their own tickets; agents and admins view and
 * manage all tickets.
 */
@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Tickets", description = "Create, list, view and manage support tickets")
@ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token (UNAUTHORIZED)",
		content = @Content(mediaType = TicketController.PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
public class TicketController {

	static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

	static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "updatedAt", "priority", "status", "ticketNumber",
			"firstResponseDueAt", "resolutionDueAt");

	static final Sort DEFAULT_SORT = Sort.by(Direction.DESC, "createdAt");

	private final TicketService ticketService;
	private final TicketConversationService conversationService;

	public TicketController(TicketService ticketService, TicketConversationService conversationService) {
		this.ticketService = ticketService;
		this.conversationService = conversationService;
	}

	@GetMapping("/{id}/messages")
	@Operation(summary = "Get ticket conversation")
	public List<TicketMessageResponse> messages(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		return conversationService.list(CurrentUser.id(jwt), id);
	}

	@PostMapping("/{id}/messages")
	@Operation(summary = "Send a ticket conversation message")
	public ResponseEntity<TicketMessageResponse> sendMessage(@PathVariable long id,
			@Valid @RequestBody CreateTicketMessageRequest request, @AuthenticationPrincipal Jwt jwt) {
		return ResponseEntity.status(201).body(conversationService.send(CurrentUser.id(jwt), id, request));
	}

	@PostMapping
	@PreAuthorize("hasRole('CUSTOMER')")
	@Operation(summary = "Create a support ticket (customer)")
	@ApiResponse(responseCode = "201", description = "Ticket created; Location points to the new ticket")
	@ApiResponse(responseCode = "400", description = "Invalid fields or inactive category (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "403", description = "Only active customers can create tickets (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		TicketResponse created = ticketService.create(CurrentUser.id(jwt), request);
		return ResponseEntity.created(URI.create("/api/v1/tickets/" + created.id())).body(created);
	}

	@GetMapping
	@Operation(summary = "List tickets",
			description = "Customers see only their own tickets. Agents and admins see all tickets with filters.")
	@ApiResponse(responseCode = "200", description = "One page of tickets")
	@ApiResponse(responseCode = "400", description = "Invalid filter, page, size or sort (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public PageResponse<TicketResponse> list(
			@RequestParam(required = false) TicketStatus status,
			@RequestParam(required = false) Priority priority,
			@RequestParam(required = false) Long categoryId,
			@RequestParam(required = false) Long assignedAgentId,
			@RequestParam(defaultValue = "false") boolean assignedToMe,
			@RequestParam(defaultValue = "false") boolean unassigned,
			@Parameter(description = "Search text in ticket number or subject")
			@RequestParam(required = false) @Size(max = 100, message = "Search text must be at most 100 characters long.") String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + PageRequests.DEFAULT_SIZE) int size,
			@RequestParam(required = false) String sort,
			@AuthenticationPrincipal Jwt jwt) {
		return ticketService.list(CurrentUser.id(jwt), status, priority, categoryId, assignedAgentId, assignedToMe,
				unassigned, q, PageRequests.of(page, size, sort, SORTABLE_FIELDS, DEFAULT_SORT));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get one ticket")
	@ApiResponse(responseCode = "200", description = "The ticket")
	@ApiResponse(responseCode = "403", description = "Customer tried to view another customer's ticket (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such ticket (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public TicketResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		return ticketService.get(CurrentUser.id(jwt), id);
	}

	@PatchMapping("/{id}")
	@PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
	@Operation(summary = "Update ticket status, priority, category or assignment (agent/admin)")
	@ApiResponse(responseCode = "200", description = "The updated ticket")
	@ApiResponse(responseCode = "400", description = "Invalid fields (VALIDATION_FAILED)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "403", description = "Customers cannot manage tickets (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such ticket (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "Invalid workflow status transition (INVALID_STATUS_TRANSITION)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public TicketResponse update(@PathVariable long id, @Valid @RequestBody UpdateTicketRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		return ticketService.update(CurrentUser.id(jwt), id, request);
	}

	@PostMapping("/{id}/close")
	@PreAuthorize("hasRole('CUSTOMER')")
	@Operation(summary = "Close own ticket (customer)")
	@ApiResponse(responseCode = "200", description = "Ticket closed")
	@ApiResponse(responseCode = "403", description = "Not the ticket owner or not a customer (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such ticket (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "Ticket is already closed (INVALID_STATUS_TRANSITION)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public TicketResponse close(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		return ticketService.closeByCustomer(CurrentUser.id(jwt), id);
	}

	@PostMapping("/{id}/reopen")
	@PreAuthorize("hasRole('CUSTOMER')")
	@Operation(summary = "Reopen own resolved ticket (customer)")
	@ApiResponse(responseCode = "200", description = "Ticket reopened to OPEN")
	@ApiResponse(responseCode = "403", description = "Not the ticket owner or not a customer (FORBIDDEN)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such ticket (NOT_FOUND)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "Only resolved tickets can be reopened (INVALID_STATUS_TRANSITION)",
			content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
	public TicketResponse reopen(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
		return ticketService.reopenByCustomer(CurrentUser.id(jwt), id);
	}

}
