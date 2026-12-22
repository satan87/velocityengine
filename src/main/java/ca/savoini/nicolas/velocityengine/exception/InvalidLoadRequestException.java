package ca.savoini.nicolas.velocityengine.exception;

/**
 * Raised when a load attempt payload cannot be parsed or fails validation.
 * The message says what is wrong, without echoing the whole payload.
 */
public class InvalidLoadRequestException extends RuntimeException {

	public InvalidLoadRequestException(String message) {

		super(message);
	}

	public InvalidLoadRequestException(String message, Throwable cause) {

		super(message, cause);
	}
}
