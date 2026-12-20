package io.github.viveksadhu9725.helpdesk.ticket;

import java.util.Objects;

import io.github.viveksadhu9725.helpdesk.common.persistence.AuditedEntity;
import io.github.viveksadhu9725.helpdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "ticket_messages")
public class TicketMessage extends AuditedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "ticket_id", nullable = false)
	private Ticket ticket;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sender_id", nullable = false)
	private User sender;

	@Column(nullable = false, length = 5000)
	private String body;

	protected TicketMessage() {}

	public TicketMessage(Ticket ticket, User sender, String body) {
		this.ticket = Objects.requireNonNull(ticket);
		this.sender = Objects.requireNonNull(sender);
		this.body = Objects.requireNonNull(body);
	}

	public Long getId() { return id; }
	public User getSender() { return sender; }
	public String getBody() { return body; }

}
