package io.github.viveksadhu9725.helpdesk.ticket.dto;

import java.time.Instant;

import io.github.viveksadhu9725.helpdesk.user.Role;

public record TicketMessageResponse(Long id, String body, Long senderId, String senderName, Role senderRole,
		Instant createdAt) {}
