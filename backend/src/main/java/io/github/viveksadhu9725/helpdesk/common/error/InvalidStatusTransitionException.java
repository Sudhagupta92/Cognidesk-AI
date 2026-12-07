package io.github.viveksadhu9725.helpdesk.common.error;

/** The requested status change is not permitted by the workflow. Answered with 409. */
public class InvalidStatusTransitionException extends ApiException {

	public InvalidStatusTransitionException(String message) {
		super(ErrorCode.INVALID_STATUS_TRANSITION, message);
	}

}
