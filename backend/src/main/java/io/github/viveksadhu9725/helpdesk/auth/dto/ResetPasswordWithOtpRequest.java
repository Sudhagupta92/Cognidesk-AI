package io.github.viveksadhu9725.helpdesk.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request body for resetting a password using a verified 6-digit email OTP. */
public record ResetPasswordWithOtpRequest(
		@Schema(example = "asha@example.com")
		@NotBlank(message = "Email is required.")
		@Email(message = "Email must be a valid email address.")
		@Size(max = 254, message = "Email must be at most 254 characters long.")
		String email,

		@Schema(example = "123456", description = "6-digit numeric verification code")
		@NotBlank(message = "Verification code is required.")
		@Pattern(regexp = "^\\d{6}$", message = "Verification code must be a 6-digit number.")
		String otp,

		@Schema(example = "Fresh-pass-2027", description = "8 to 72 characters with at least one letter and one digit")
		@NotNull(message = "New password is required.")
		String newPassword,

		@Schema(example = "Fresh-pass-2027")
		@NotNull(message = "Password confirmation is required.")
		String confirmPassword) {

	public ResetPasswordWithOtpRequest {
		email = email == null ? null : email.strip();
		otp = otp == null ? null : otp.strip();
	}

	/** Never prints the OTP or passwords, so a request can be logged safely. */
	@Override
	public String toString() {
		return "ResetPasswordWithOtpRequest[email=" + email + "]";
	}

}
