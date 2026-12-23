package ca.savoini.nicolas.velocityengine.requestlog;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboundRequestLogFilterTest {

	private static final String REQUEST_BODY = "{\"id\":\"1\"}";
	private static final String RESPONSE_BODY = "{\"accepted\":true}";

	@Mock
	private InboundRequestLogService inboundRequestLogService;

	private InboundRequestLogFilter inboundRequestLogFilter;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;

	@BeforeEach
	void setUp() {

		inboundRequestLogFilter = new InboundRequestLogFilter(inboundRequestLogService,
				new InboundRequestLogProperties(List.of("/api/"), List.of()));
		request = new MockHttpServletRequest("POST", "/api/load");
		request.setContent(REQUEST_BODY.getBytes(StandardCharsets.UTF_8));
		response = new MockHttpServletResponse();
	}

	@Test
	void apiCallIsRecordedWithRequestAndResponseBodies() throws Exception {

		inboundRequestLogFilter.doFilter(request, response, readBodyAndAnswer(201));

		ArgumentCaptor<byte[]> requestBody = ArgumentCaptor.forClass(byte[].class);
		ArgumentCaptor<byte[]> responseBody = ArgumentCaptor.forClass(byte[].class);
		verify(inboundRequestLogService).saveRequestLog(eq(request), requestBody.capture(), isNull(), eq(201), responseBody.capture(), any(Instant.class));
		assertThat(new String(requestBody.getValue(), StandardCharsets.UTF_8)).isEqualTo(REQUEST_BODY);
		assertThat(new String(responseBody.getValue(), StandardCharsets.UTF_8)).isEqualTo(RESPONSE_BODY);
	}

	@Test
	void responseBodyStillReachesTheClient() throws Exception {

		inboundRequestLogFilter.doFilter(request, response, readBodyAndAnswer(200));

		assertThat(response.getContentAsString()).isEqualTo(RESPONSE_BODY);
	}

	@Test
	void failedRequestIsRecordedAsInternalServerErrorAndTheErrorIsRethrown() {

		FilterChain failingChain = (chainRequest, chainResponse) -> {
			throw new IllegalStateException("boom");
		};

		assertThatThrownBy(() -> inboundRequestLogFilter.doFilter(request, response, failingChain))
				.isInstanceOf(IllegalStateException.class);
		verify(inboundRequestLogService).saveRequestLog(eq(request), any(byte[].class), isNull(), eq(500), any(byte[].class), any(Instant.class));
	}

	@Test
	void multipartSummaryIsTakenBeforeTheRequestAndRecordedWithIt() throws Exception {

		request.setRequestURI("/api/file/file-import");
		when(inboundRequestLogService.summarizeMultipart(request)).thenReturn("{\"parts\":[]}");

		inboundRequestLogFilter.doFilter(request, response, readBodyAndAnswer(200));

		verify(inboundRequestLogService).saveRequestLog(eq(request), any(byte[].class), eq("{\"parts\":[]}"), eq(200), any(byte[].class), any(Instant.class));
	}

	@Test
	void excludedPathIsNotRecorded() throws ServletException, IOException {

		InboundRequestLogFilter filterExcludingFiles = new InboundRequestLogFilter(inboundRequestLogService,
				new InboundRequestLogProperties(List.of("/api/"), List.of("/api/file/")));
		request.setRequestURI("/api/file/file-import");

		filterExcludingFiles.doFilter(request, response, readBodyAndAnswer(200));

		verifyNoInteractions(inboundRequestLogService);
	}

	@Test
	void pathOutsideTheApiIsNotRecorded() throws ServletException, IOException {

		request.setRequestURI("/actuator/health");

		inboundRequestLogFilter.doFilter(request, response, readBodyAndAnswer(200));

		verify(inboundRequestLogService, never()).saveRequestLog(any(), any(), any(), anyInt(), any(), any());
	}

	/** Reads the request body (as a controller would) and writes a response. */
	private static FilterChain readBodyAndAnswer(int status) {

		return (chainRequest, chainResponse) -> {
			chainRequest.getInputStream().readAllBytes();
			((HttpServletResponse) chainResponse).setStatus(status);
			chainResponse.getWriter().write(RESPONSE_BODY);
			chainResponse.getWriter().flush();
		};
	}
}
