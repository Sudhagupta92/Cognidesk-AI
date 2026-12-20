package io.github.viveksadhu9725.helpdesk.ticket.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTicketMessageRequest(@NotBlank @Size(max = 5000) String body) {}
