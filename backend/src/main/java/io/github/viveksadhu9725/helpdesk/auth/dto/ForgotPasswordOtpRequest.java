package io.github.viveksadhu9725.helpdesk.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for initiating an email OTP password reset. */
public record ForgotPasswordOtpRequest(
		@Schema(example = "asha@example.com")
		@NotBlank(message = "Email is required.")
		@Email(message = "Email must be a valid email address.")
		@Size(max = 254, message = "Email must be at most 254 characters long.")
		String email) {

	public ForgotPasswordOtpRequest {
		email = email == null ? null : email.strip();
	}

}
