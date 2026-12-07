package io.github.viveksadhu9725.helpdesk.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Admin-initiated password reset for a target user account. */
public record AdminResetPasswordRequest(
		@Schema(example = "Fresh-pass-2027", description = "8 to 72 characters with at least one letter and one digit")
		@NotNull(message = "New password is required.")
		String newPassword) {

	/** Never prints the password, so a request can be logged safely. */
	@Override
	public String toString() {
		return "AdminResetPasswordRequest[]";
	}

}
