package io.github.viveksadhu9725.helpdesk.ticket;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ticket workflow states. Valid transitions are enforced by {@link #canTransitionTo(TicketStatus)}
 * so invalid jumps (such as modifying a closed ticket) return 409 {@code INVALID_STATUS_TRANSITION}.
 */
public enum TicketStatus {

	OPEN, IN_PROGRESS, WAITING_FOR_CUSTOMER, RESOLVED, CLOSED;

	private Set<TicketStatus> allowedNext() {
		return switch (this) {
			case OPEN -> EnumSet.of(IN_PROGRESS, WAITING_FOR_CUSTOMER, RESOLVED, CLOSED);
			case IN_PROGRESS -> EnumSet.of(WAITING_FOR_CUSTOMER, RESOLVED, CLOSED);
			case WAITING_FOR_CUSTOMER -> EnumSet.of(IN_PROGRESS, RESOLVED, CLOSED);
			case RESOLVED -> EnumSet.of(CLOSED, IN_PROGRESS, OPEN);
			case CLOSED -> EnumSet.noneOf(TicketStatus.class);
		};
	}

	public boolean canTransitionTo(TicketStatus next) {
		return next != null && allowedNext().contains(next);
	}

}
