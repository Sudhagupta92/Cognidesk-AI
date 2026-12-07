package io.github.viveksadhu9725.helpdesk.ticket.dto;

import io.github.viveksadhu9725.helpdesk.sla.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Customer request to create a support ticket. Surrounding whitespace is trimmed before validation. */
public record CreateTicketRequest(
		@Schema(example = "Unable to connect to campus Wi-Fi")
		@NotBlank(message = "Subject is required.")
		@Size(max = 200, message = "Subject must be at most 200 characters long.")
		String subject,

		@Schema(example = "My laptop connects to the network but shows no internet access in Lab 2.")
		@NotBlank(message = "Description is required.")
		@Size(max = 5000, message = "Description must be at most 5000 characters long.")
		String description,

		@Schema(example = "3")
		@NotNull(message = "Category is required.")
		Long categoryId,

		@Schema(example = "HIGH")
		@NotNull(message = "Priority is required.")
		Priority priority) {

	public CreateTicketRequest {
		subject = subject == null ? null : subject.strip();
		description = description == null ? null : description.strip();
	}

}
