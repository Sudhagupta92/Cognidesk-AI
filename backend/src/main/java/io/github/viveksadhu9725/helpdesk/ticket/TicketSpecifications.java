package io.github.viveksadhu9725.helpdesk.ticket;

import java.util.Locale;

import org.springframework.data.jpa.domain.PredicateSpecification;

import io.github.viveksadhu9725.helpdesk.sla.Priority;

/** Filter predicates for ticket lists, combined with AND. */
final class TicketSpecifications {

	private static final char ESCAPE = '\\';

	private TicketSpecifications() {
	}

	static PredicateSpecification<Ticket> hasCustomerId(long customerId) {
		return (ticket, builder) -> builder.equal(ticket.get("customer").get("id"), customerId);
	}

	static PredicateSpecification<Ticket> hasStatus(TicketStatus status) {
		return (ticket, builder) -> builder.equal(ticket.get("status"), status);
	}

	static PredicateSpecification<Ticket> hasPriority(Priority priority) {
		return (ticket, builder) -> builder.equal(ticket.get("priority"), priority);
	}

	static PredicateSpecification<Ticket> hasCategoryId(long categoryId) {
		return (ticket, builder) -> builder.equal(ticket.get("category").get("id"), categoryId);
	}

	static PredicateSpecification<Ticket> hasAssignedAgentId(long agentId) {
		return (ticket, builder) -> builder.equal(ticket.get("assignedAgent").get("id"), agentId);
	}

	static PredicateSpecification<Ticket> isUnassigned() {
		return (ticket, builder) -> builder.isNull(ticket.get("assignedAgent"));
	}

	static PredicateSpecification<Ticket> numberOrSubjectContains(String text) {
		String pattern = "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%";
		return (ticket, builder) -> builder.or(
				builder.like(builder.lower(ticket.get("ticketNumber")), pattern, ESCAPE),
				builder.like(builder.lower(ticket.get("subject")), pattern, ESCAPE));
	}

	private static String escapeLike(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
