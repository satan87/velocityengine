package ca.savoini.nicolas.velocityengine.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalControllerAdviceTest {

	private final GlobalControllerAdvice globalControllerAdvice = new GlobalControllerAdvice();

	@Test
	void missingPartReturnsBadRequestNamingThePart() {

		ProblemDetail problemDetail = globalControllerAdvice.handleMissingPart(new MissingServletRequestPartException("file"));

		assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
		assertThat(problemDetail.getDetail()).contains("file");
	}

	@Test
	void uploadTooLargeReturnsContentTooLarge() {

		ProblemDetail problemDetail = globalControllerAdvice.handleMaxUploadSize(new MaxUploadSizeExceededException(1_000L));

		assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE.value());
	}

	@Test
	void invalidMultipartReturnsBadRequest() {

		ProblemDetail problemDetail = globalControllerAdvice.handleMultipart(new MultipartException("malformed"));

		assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
	}

	@Test
	void unexpectedErrorReturnsInternalServerErrorWithoutInternalDetails() {

		ProblemDetail problemDetail = globalControllerAdvice.handleUnexpected(new IllegalStateException("database password is wrong"));

		assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
		assertThat(problemDetail.getDetail()).doesNotContain("password");
	}
}
