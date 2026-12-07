package io.github.viveksadhu9725.helpdesk.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request body for verifying a 6-digit password reset OTP. */
public record VerifyOtpRequest(
		@Schema(example = "asha@example.com")
		@NotBlank(message = "Email is required.")
		@Email(message = "Email must be a valid email address.")
		@Size(max = 254, message = "Email must be at most 254 characters long.")
		String email,

		@Schema(example = "123456", description = "6-digit numeric verification code")
		@NotBlank(message = "Verification code is required.")
		@Pattern(regexp = "^\\d{6}$", message = "Verification code must be a 6-digit number.")
		String otp) {

	public VerifyOtpRequest {
		email = email == null ? null : email.strip();
		otp = otp == null ? null : otp.strip();
	}

	/** Never prints the OTP, so a request can be logged safely. */
	@Override
	public String toString() {
		return "VerifyOtpRequest[email=" + email + "]";
	}

}
