package io.github.viveksadhu9725.helpdesk.rag;

import io.github.viveksadhu9725.helpdesk.common.error.ApiException;
import io.github.viveksadhu9725.helpdesk.common.error.ErrorCode;

/** Raised when the configured AI/embedding provider is unavailable or not yet enabled. Answered with 503. */
public class AiUnavailableException extends ApiException {

	public AiUnavailableException(String message) {
		super(ErrorCode.AI_UNAVAILABLE, message);
	}

}
