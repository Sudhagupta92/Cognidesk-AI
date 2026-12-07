package io.github.viveksadhu9725.helpdesk.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.PredicateSpecification;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.viveksadhu9725.helpdesk.category.Category;
import io.github.viveksadhu9725.helpdesk.category.CategoryRepository;
import io.github.viveksadhu9725.helpdesk.common.error.FieldViolation;
import io.github.viveksadhu9725.helpdesk.common.error.ForbiddenException;
import io.github.viveksadhu9725.helpdesk.common.error.InvalidStatusTransitionException;
import io.github.viveksadhu9725.helpdesk.common.error.NotFoundException;
import io.github.viveksadhu9725.helpdesk.common.error.RequestValidationException;
import io.github.viveksadhu9725.helpdesk.common.web.PageResponse;
import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.github.viveksadhu9725.helpdesk.sla.SlaDueTimes;
import io.github.viveksadhu9725.helpdesk.sla.SlaPolicyService;
import io.github.viveksadhu9725.helpdesk.ticket.dto.CreateTicketRequest;
import io.github.viveksadhu9725.helpdesk.ticket.dto.TicketResponse;
import io.github.viveksadhu9725.helpdesk.ticket.dto.UpdateTicketRequest;
import io.github.viveksadhu9725.helpdesk.user.Role;
import io.github.viveksadhu9725.helpdesk.user.User;
import io.github.viveksadhu9725.helpdesk.user.UserRepository;

@Service
public class TicketService {

	static final String NOT_FOUND = "Ticket not found";

	static final String FORBIDDEN_OWNERSHIP = "You can only access your own tickets.";

	static final String ACCOUNT_DISABLED = "Your account is disabled or no longer active.";

	private static final Logger log = LoggerFactory.getLogger(TicketService.class);

	private final TicketRepository tickets;

	private final CategoryRepository categories;

	private final UserRepository users;

	private final SlaPolicyService slaPolicies;

	private final Clock clock;

	public TicketService(TicketRepository tickets, CategoryRepository categories, UserRepository users,
			SlaPolicyService slaPolicies, Clock clock) {
		this.tickets = tickets;
		this.categories = categories;
		this.users = users;
		this.slaPolicies = slaPolicies;
		this.clock = clock;
	}

	@Transactional
	public TicketResponse create(long actorId, CreateTicketRequest request) {
		User customer = requireActiveUser(actorId);
		if (customer.getRole() != Role.CUSTOMER) {
			throw new ForbiddenException("Only customers can create tickets.");
		}
		Category category = requireActiveCategory(request.categoryId());
		Instant now = Instant.now(clock);
		SlaDueTimes dueTimes = slaPolicies.dueTimes(request.priority(), now);
		String ticketNumber = "HD-" + tickets.nextTicketSequenceValue();
		Ticket ticket = new Ticket(ticketNumber, request.subject(), request.description(), category, request.priority(),
				customer, dueTimes);
		Ticket saved = tickets.saveAndFlush(ticket);
		log.info("Customer {} created ticket {} ({})", actorId, saved.getTicketNumber(), saved.getPriority());
		return TicketMapper.toResponse(saved);
	}

	@Transactional(readOnly = true)
	public PageResponse<TicketResponse> list(long actorId, TicketStatus status, Priority priority, Long categoryId,
			Long assignedAgentId, boolean assignedToMe, boolean unassigned, String q, Pageable pageable) {
		User actor = requireActiveUser(actorId);
		List<PredicateSpecification<Ticket>> filters = new ArrayList<>();
		if (actor.getRole() == Role.CUSTOMER) {
			filters.add(TicketSpecifications.hasCustomerId(actor.getId()));
		}
		else if (unassigned) {
			filters.add(TicketSpecifications.isUnassigned());
		}
		else if (assignedToMe) {
			filters.add(TicketSpecifications.hasAssignedAgentId(actor.getId()));
		}
		else if (assignedAgentId != null) {
			filters.add(TicketSpecifications.hasAssignedAgentId(assignedAgentId));
		}
		if (status != null) {
			filters.add(TicketSpecifications.hasStatus(status));
		}
		if (priority != null) {
			filters.add(TicketSpecifications.hasPriority(priority));
		}
		if (categoryId != null) {
			filters.add(TicketSpecifications.hasCategoryId(categoryId));
		}
		if (q != null && !q.isBlank()) {
			filters.add(TicketSpecifications.numberOrSubjectContains(q.strip()));
		}
		Specification<Ticket> where = Specification.where(PredicateSpecification.allOf(filters));
		return PageResponse.from(tickets.findAll(where, pageable), TicketMapper::toResponse);
	}

	@Transactional(readOnly = true)
	public TicketResponse get(long actorId, long ticketId) {
		User actor = requireActiveUser(actorId);
		Ticket ticket = findWithDetails(ticketId);
		if (actor.getRole() == Role.CUSTOMER && !ticket.getCustomer().getId().equals(actor.getId())) {
			throw new ForbiddenException(FORBIDDEN_OWNERSHIP);
		}
		return TicketMapper.toResponse(ticket);
	}

	@Transactional
	public TicketResponse update(long actorId, long ticketId, UpdateTicketRequest request) {
		User actor = requireActiveUser(actorId);
		if (actor.getRole() != Role.AGENT && actor.getRole() != Role.ADMIN) {
			throw new ForbiddenException("Only agents and admins can update tickets.");
		}
		if (Boolean.TRUE.equals(request.unassign()) && request.assignedAgentId() != null) {
			throw new RequestValidationException(List
				.of(new FieldViolation("assignedAgentId", "Cannot specify assignedAgentId when unassign is true.")));
		}
		Ticket ticket = findWithDetails(ticketId);
		if (request.categoryId() != null && !request.categoryId().equals(ticket.getCategory().getId())) {
			ticket.changeCategory(requireActiveCategory(request.categoryId()));
		}
		if (request.priority() != null && request.priority() != ticket.getPriority()) {
			ticket.changePriority(request.priority(), slaPolicies.dueTimes(request.priority(), ticket.getCreatedAt()));
		}
		if (Boolean.TRUE.equals(request.unassign())) {
			ticket.unassign();
		}
		else if (request.assignedAgentId() != null) {
			ticket.assignTo(requireAssignableStaff(request.assignedAgentId()));
		}
		if (request.status() != null && request.status() != ticket.getStatus()) {
			if (!ticket.getStatus().canTransitionTo(request.status())) {
				throw new InvalidStatusTransitionException(
						"Cannot change status from " + ticket.getStatus() + " to " + request.status() + ".");
			}
			ticket.transitionTo(request.status(), Instant.now(clock), true);
		}
		Ticket saved = tickets.saveAndFlush(ticket);
		log.info("Staff {} ({}) updated ticket {}", actorId, actor.getRole(), saved.getTicketNumber());
		return TicketMapper.toResponse(saved);
	}

	@Transactional
	public TicketResponse closeByCustomer(long actorId, long ticketId) {
		Ticket ticket = findOwnedCustomerTicket(actorId, ticketId);
		if (ticket.getStatus() == TicketStatus.CLOSED) {
			throw new InvalidStatusTransitionException("Ticket is already closed.");
		}
		ticket.transitionTo(TicketStatus.CLOSED, Instant.now(clock), false);
		Ticket saved = tickets.saveAndFlush(ticket);
		log.info("Customer {} closed ticket {}", actorId, saved.getTicketNumber());
		return TicketMapper.toResponse(saved);
	}

	@Transactional
	public TicketResponse reopenByCustomer(long actorId, long ticketId) {
		Ticket ticket = findOwnedCustomerTicket(actorId, ticketId);
		if (ticket.getStatus() != TicketStatus.RESOLVED) {
			throw new InvalidStatusTransitionException("Only resolved tickets can be reopened.");
		}
		ticket.transitionTo(TicketStatus.OPEN, Instant.now(clock), false);
		Ticket saved = tickets.saveAndFlush(ticket);
		log.info("Customer {} reopened ticket {}", actorId, saved.getTicketNumber());
		return TicketMapper.toResponse(saved);
	}

	private Ticket findOwnedCustomerTicket(long actorId, long ticketId) {
		User actor = requireActiveUser(actorId);
		if (actor.getRole() != Role.CUSTOMER) {
			throw new ForbiddenException("Only the ticket owner can perform this action.");
		}
		Ticket ticket = findWithDetails(ticketId);
		if (!ticket.getCustomer().getId().equals(actor.getId())) {
			throw new ForbiddenException(FORBIDDEN_OWNERSHIP);
		}
		return ticket;
	}

	private Ticket findWithDetails(long ticketId) {
		return tickets.findWithDetailsById(ticketId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
	}

	private User requireActiveUser(long actorId) {
		return users.findById(actorId)
			.filter(User::isActive)
			.orElseThrow(() -> new ForbiddenException(ACCOUNT_DISABLED));
	}

	private Category requireActiveCategory(long categoryId) {
		return categories.findById(categoryId)
			.filter(Category::isActive)
			.orElseThrow(() -> new RequestValidationException(
					List.of(new FieldViolation("categoryId", "Category must refer to an active category."))));
	}

	private User requireAssignableStaff(long staffId) {
		return users.findById(staffId)
			.filter(user -> user.isActive() && (user.getRole() == Role.AGENT || user.getRole() == Role.ADMIN))
			.orElseThrow(() -> new RequestValidationException(
					List.of(new FieldViolation("assignedAgentId", "Assigned user must be an active agent or admin."))));
	}

}
