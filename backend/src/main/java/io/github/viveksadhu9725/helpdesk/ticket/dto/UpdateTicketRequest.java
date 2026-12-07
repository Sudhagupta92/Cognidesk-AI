package io.github.viveksadhu9725.helpdesk.ticket.dto;

import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.github.viveksadhu9725.helpdesk.ticket.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Partial update by an agent or admin. Null fields remain unchanged; set {@code unassign} to
 * {@code true} to clear the assigned agent.
 */
public record UpdateTicketRequest(
		@Schema(example = "IN_PROGRESS", nullable = true)
		TicketStatus status,

		@Schema(example = "URGENT", nullable = true)
		Priority priority,

		@Schema(example = "3", nullable = true)
		Long categoryId,

		@Schema(example = "12", nullable = true)
		Long assignedAgentId,

		@Schema(example = "false", nullable = true)
		Boolean unassign) {
}
