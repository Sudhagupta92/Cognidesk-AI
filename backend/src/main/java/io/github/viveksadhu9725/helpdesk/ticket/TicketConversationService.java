package io.github.viveksadhu9725.helpdesk.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.viveksadhu9725.helpdesk.common.error.ForbiddenException;
import io.github.viveksadhu9725.helpdesk.common.error.NotFoundException;
import io.github.viveksadhu9725.helpdesk.ticket.dto.CreateTicketMessageRequest;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketMessageResponse;
import io.github.viveksadhu9725.helpdesk.user.Role;
import io.github.viveksadhu9725.helpdesk.user.User;
import io.github.viveksadhu9725.helpdesk.user.UserRepository;

@Service
public class TicketConversationService {

	private final TicketRepository tickets;
	private final TicketMessageRepository messages;
	private final UserRepository users;
	private final Clock clock;

	public TicketConversationService(TicketRepository tickets, TicketMessageRepository messages, UserRepository users,
			Clock clock) {
		this.tickets = tickets;
		this.messages = messages;
		this.users = users;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<TicketMessageResponse> list(long actorId, long ticketId) {
		Ticket ticket = authorize(actorId, ticketId);
		return messages.findByTicketIdOrderByCreatedAtAsc(ticket.getId()).stream()
			.map(TicketConversationService::toResponse).toList();
	}

	@Transactional
	public TicketMessageResponse send(long actorId, long ticketId, CreateTicketMessageRequest request) {
		Ticket ticket = authorize(actorId, ticketId);
		User sender = users.findById(actorId).orElseThrow(() -> new ForbiddenException("Your account is disabled or no longer active."));
		String body = request.body().strip();
		if (body.isEmpty()) throw new ForbiddenException("Message cannot be empty.");
		TicketMessage saved = messages.saveAndFlush(new TicketMessage(ticket, sender, body));
		return new TicketMessageResponse(saved.getId(), saved.getBody(), sender.getId(), sender.getFullName(),
			sender.getRole(), Instant.now(clock));
	}

	private Ticket authorize(long actorId, long ticketId) {
		User actor = users.findById(actorId).filter(User::isActive)
			.orElseThrow(() -> new ForbiddenException("Your account is disabled or no longer active."));
		Ticket ticket = tickets.findWithDetailsById(ticketId).orElseThrow(() -> new NotFoundException("Ticket not found"));
		if (actor.getRole() == Role.CUSTOMER && !ticket.getCustomer().getId().equals(actorId)) {
			throw new ForbiddenException("You can only access your own tickets.");
		}
		if (actor.getRole() != Role.CUSTOMER && actor.getRole() != Role.AGENT && actor.getRole() != Role.ADMIN) {
			throw new ForbiddenException("You are not authorized to access this conversation.");
		}
		return ticket;
	}

	private static TicketMessageResponse toResponse(TicketMessage message) {
		User sender = message.getSender();
		return new TicketMessageResponse(message.getId(), message.getBody(), sender.getId(), sender.getFullName(),
			sender.getRole(), message.getCreatedAt());
	}
}
