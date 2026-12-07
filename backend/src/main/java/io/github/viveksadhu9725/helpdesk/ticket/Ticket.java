package io.github.viveksadhu9725.helpdesk.ticket;

import java.time.Instant;
import java.util.Objects;

import io.github.viveksadhu9725.helpdesk.category.Category;
import io.github.viveksadhu9725.helpdesk.common.persistence.AuditedEntity;
import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.github.viveksadhu9725.helpdesk.sla.SlaDueTimes;
import io.github.viveksadhu9725.helpdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A customer support ticket with a unique {@code HD-xxxx} number, category, priority, SLA due
 * timestamps and status workflow.
 */
@Entity
@Table(name = "tickets")
public class Ticket extends AuditedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "ticket_number", nullable = false, length = 20)
	private String ticketNumber;

	@Column(nullable = false, length = 200)
	private String subject;

	@Column(nullable = false, length = 5000)
	private String description;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "category_id", nullable = false)
	private Category category;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Priority priority;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private TicketStatus status;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false)
	private User customer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "assigned_agent_id")
	private User assignedAgent;

	@Column(name = "first_response_due_at", nullable = false)
	private Instant firstResponseDueAt;

	@Column(name = "resolution_due_at", nullable = false)
	private Instant resolutionDueAt;

	@Column(name = "first_responded_at")
	private Instant firstRespondedAt;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	@Column(name = "closed_at")
	private Instant closedAt;

	/** For JPA only. */
	protected Ticket() {
	}

	public Ticket(String ticketNumber, String subject, String description, Category category, Priority priority,
			User customer, SlaDueTimes dueTimes) {
		this.ticketNumber = Objects.requireNonNull(ticketNumber, "ticketNumber must not be null");
		this.subject = Objects.requireNonNull(subject, "subject must not be null");
		this.description = Objects.requireNonNull(description, "description must not be null");
		this.category = Objects.requireNonNull(category, "category must not be null");
		this.priority = Objects.requireNonNull(priority, "priority must not be null");
		this.customer = Objects.requireNonNull(customer, "customer must not be null");
		Objects.requireNonNull(dueTimes, "dueTimes must not be null");
		this.firstResponseDueAt = Objects.requireNonNull(dueTimes.firstResponseDueAt());
		this.resolutionDueAt = Objects.requireNonNull(dueTimes.resolutionDueAt());
		this.status = TicketStatus.OPEN;
	}

	public void changeCategory(Category category) {
		this.category = Objects.requireNonNull(category, "category must not be null");
	}

	public void changePriority(Priority priority, SlaDueTimes dueTimes) {
		this.priority = Objects.requireNonNull(priority, "priority must not be null");
		Objects.requireNonNull(dueTimes, "dueTimes must not be null");
		this.firstResponseDueAt = Objects.requireNonNull(dueTimes.firstResponseDueAt());
		this.resolutionDueAt = Objects.requireNonNull(dueTimes.resolutionDueAt());
	}

	public void assignTo(User agent) {
		this.assignedAgent = Objects.requireNonNull(agent, "agent must not be null");
	}

	public void unassign() {
		this.assignedAgent = null;
	}

	public void transitionTo(TicketStatus next, Instant at, boolean staffAction) {
		Objects.requireNonNull(next, "next status must not be null");
		Objects.requireNonNull(at, "timestamp must not be null");
		if (staffAction && this.firstRespondedAt == null
				&& (next == TicketStatus.IN_PROGRESS || next == TicketStatus.WAITING_FOR_CUSTOMER
						|| next == TicketStatus.RESOLVED)) {
			this.firstRespondedAt = at;
		}
		if (next == TicketStatus.RESOLVED) {
			this.resolvedAt = at;
		}
		else if (this.status == TicketStatus.RESOLVED && (next == TicketStatus.OPEN || next == TicketStatus.IN_PROGRESS)) {
			this.resolvedAt = null;
		}
		if (next == TicketStatus.CLOSED) {
			this.closedAt = at;
		}
		this.status = next;
	}

	public Long getId() {
		return id;
	}

	public String getTicketNumber() {
		return ticketNumber;
	}

	public String getSubject() {
		return subject;
	}

	public String getDescription() {
		return description;
	}

	public Category getCategory() {
		return category;
	}

	public Priority getPriority() {
		return priority;
	}

	public TicketStatus getStatus() {
		return status;
	}

	public User getCustomer() {
		return customer;
	}

	public User getAssignedAgent() {
		return assignedAgent;
	}

	public Instant getFirstResponseDueAt() {
		return firstResponseDueAt;
	}

	public Instant getResolutionDueAt() {
		return resolutionDueAt;
	}

	public Instant getFirstRespondedAt() {
		return firstRespondedAt;
	}

	public Instant getResolvedAt() {
		return resolvedAt;
	}

	public Instant getClosedAt() {
		return closedAt;
	}

	@Override
	public boolean equals(Object other) {
		return this == other || (other instanceof Ticket ticket && id != null && id.equals(ticket.id));
	}

	@Override
	public int hashCode() {
		return Ticket.class.hashCode();
	}

	@Override
	public String toString() {
		return "Ticket[id=" + id + ", ticketNumber=" + ticketNumber + ", status=" + status + ", priority=" + priority
				+ "]";
	}

}
