package io.github.viveksadhu9725.helpdesk.common.error;

/** Raised when a password reset OTP is invalid, expired, locked out, or already used. */
public class InvalidOtpException extends ApiException {

	public InvalidOtpException(String message) {
		super(ErrorCode.BAD_REQUEST, message);
	}

}
