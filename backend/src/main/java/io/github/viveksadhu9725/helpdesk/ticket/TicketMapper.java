package io.github.viveksadhu9725.helpdesk.ticket;

import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketResponse;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketResponse.CategorySummary;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketResponse.UserSummary;
import io.github.viveksadhu9725.helpdesk.user.User;

final class TicketMapper {

	private TicketMapper() {
	}

	static TicketResponse toResponse(Ticket ticket) {
		return new TicketResponse(
				ticket.getId(),
				ticket.getTicketNumber(),
				ticket.getSubject(),
				ticket.getDescription(),
				new CategorySummary(ticket.getCategory().getId(), ticket.getCategory().getName()),
				ticket.getPriority(),
				ticket.getStatus(),
				toUserSummary(ticket.getCustomer()),
				ticket.getAssignedAgent() == null ? null : toUserSummary(ticket.getAssignedAgent()),
				ticket.getFirstResponseDueAt(),
				ticket.getResolutionDueAt(),
				ticket.getFirstRespondedAt(),
				ticket.getResolvedAt(),
				ticket.getClosedAt(),
				ticket.getCreatedAt(),
				ticket.getUpdatedAt());
	}

	private static UserSummary toUserSummary(User user) {
		return new UserSummary(user.getId(), user.getFullName(), user.getEmail());
	}

}
