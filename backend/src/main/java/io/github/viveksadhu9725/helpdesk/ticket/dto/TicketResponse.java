package io.github.viveksadhu9725.helpdesk.ticket.dto;

import java.time.Instant;

import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.github.viveksadhu9725.helpdesk.ticket.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Ticket representation returned by the API. */
public record TicketResponse(
		@Schema(example = "1")
		Long id,

		@Schema(example = "HD-1001")
		String ticketNumber,

		@Schema(example = "Unable to connect to campus Wi-Fi")
		String subject,

		String description,

		CategorySummary category,

		Priority priority,

		TicketStatus status,

		UserSummary customer,

		@Schema(nullable = true)
		UserSummary assignedAgent,

		Instant firstResponseDueAt,

		Instant resolutionDueAt,

		@Schema(nullable = true)
		Instant firstRespondedAt,

		@Schema(nullable = true)
		Instant resolvedAt,

		@Schema(nullable = true)
		Instant closedAt,

		Instant createdAt,

		Instant updatedAt) {

	public record CategorySummary(Long id, String name) {
	}

	public record UserSummary(Long id, String fullName, String email) {
	}

}
