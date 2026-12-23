package ca.savoini.nicolas.velocityengine.controller;

import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Translates exceptions into RFC 9457 problem details, the same way for every controller.
 */
@Slf4j
@RestControllerAdvice
public class GlobalControllerAdvice {

	@ExceptionHandler(MissingServletRequestPartException.class)
	public ProblemDetail handleMissingPart(MissingServletRequestPartException exception) {

		log.warn("Request rejected, missing multipart part [partName={}]",
				exception.getRequestPartName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Missing request part: " + exception.getRequestPartName());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException exception) {

		log.warn("Request rejected, upload too large [maxUploadSizeBytes={}]",
				exception.getMaxUploadSize());
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
				"Uploaded file exceeds the maximum allowed size");
	}

	@ExceptionHandler(MultipartException.class)
	public ProblemDetail handleMultipart(MultipartException exception) {

		log.warn("Request rejected, invalid multipart request [message={}]",
				exception.getMessage());
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Invalid multipart request");
	}

	@ExceptionHandler(InvalidLoadRequestException.class)
	public ProblemDetail handleInvalidLoadRequest(InvalidLoadRequestException exception) {

		log.warn("Request rejected, invalid load request [message={}]",
				exception.getMessage());
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ProblemDetail handleNotReadable(HttpMessageNotReadableException exception) {

		log.warn("Request rejected, unreadable body [message={}]",
				exception.getMessage());
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request body is missing or unreadable");
	}

	/**
	 * Last resort. Spring MVC exceptions (wrong content type, wrong method, unknown path, ...) carry
	 * their own status and problem detail: they are returned as is instead of becoming a 500.
	 */
	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception exception) {

		if (exception instanceof ErrorResponse errorResponse) {
			log.warn("Request rejected [status={}, exception={}]",
					errorResponse.getStatusCode().value(), exception.getClass().getSimpleName());
			return errorResponse.getBody();
		}
		log.error("Unexpected error while handling request", exception);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
				"An unexpected error occurred");
	}
}
