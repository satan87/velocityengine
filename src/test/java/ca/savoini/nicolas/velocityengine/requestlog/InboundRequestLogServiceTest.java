package ca.savoini.nicolas.velocityengine.requestlog;

import ca.savoini.nicolas.velocityengine.entity.InboundRequestLog;
import ca.savoini.nicolas.velocityengine.repository.InboundRequestLogRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import org.springframework.mock.web.MockPart;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboundRequestLogServiceTest {

	private static final Instant RECEIVED_AT = Instant.parse("2026-01-01T10:00:00Z");

	@Mock
	private InboundRequestLogRepository inboundRequestLogRepository;

	private InboundRequestLogService inboundRequestLogService;
	private MockHttpServletRequest request;

	@BeforeEach
	void setUp() {

		inboundRequestLogService = new InboundRequestLogService(inboundRequestLogRepository, JsonMapper.builder().build());
		request = new MockHttpServletRequest("POST", "/api/load");
		request.setQueryString("dryRun=false");
		request.setContentType("application/json");
		request.setRemoteAddr("10.0.0.1");
		MDC.put(TraceContext.TRACE_ID_KEY, "trace-1");
		MDC.put(TraceContext.SPAN_ID_KEY, "span-1");
	}

	@AfterEach
	void clearMdc() {

		MDC.clear();
	}

	@Test
	void requestAndResponseAreRecordedInOneRow() {

		inboundRequestLogService.saveRequestLog(request, bytes("{\"id\":\"1\"}"), null, 200, bytes("{\"accepted\":true}"), RECEIVED_AT);

		InboundRequestLog inboundRequestLog = savedLog();
		assertThat(inboundRequestLog.getTraceId()).isEqualTo("trace-1");
		assertThat(inboundRequestLog.getSpanId()).isEqualTo("span-1");
		assertThat(inboundRequestLog.getHttpMethod()).isEqualTo("POST");
		assertThat(inboundRequestLog.getUrlPath()).isEqualTo("/api/load");
		assertThat(inboundRequestLog.getQueryString()).isEqualTo("dryRun=false");
		assertThat(inboundRequestLog.getContentType()).isEqualTo("application/json");
		assertThat(inboundRequestLog.getClientIp()).isEqualTo("10.0.0.1");
		assertThat(inboundRequestLog.getRequestBody()).isEqualTo("{\"id\":\"1\"}");
		assertThat(inboundRequestLog.getResponseStatus()).isEqualTo((short) 200);
		assertThat(inboundRequestLog.getResponseBody()).isEqualTo("{\"accepted\":true}");
		assertThat(inboundRequestLog.getReceivedAt()).isEqualTo(RECEIVED_AT);
		assertThat(inboundRequestLog.getCompletedAt()).isAfterOrEqualTo(RECEIVED_AT);
		assertThat(inboundRequestLog.getDurationMs()).isNotNegative();
	}

	@Test
	void sensitiveHeadersAreMaskedOthersAreKept() {

		request.addHeader("Authorization", "Bearer secret-token");
		request.addHeader("Cookie", "session=abc");
		request.addHeader("X-Api-Key", "key-123");
		request.addHeader("Accept", "application/json");

		inboundRequestLogService.saveRequestLog(request, null, null, 200, null, RECEIVED_AT);

		String requestHeaders = savedLog().getRequestHeaders();
		assertThat(requestHeaders).doesNotContain("secret-token", "session=abc", "key-123");
		assertThat(requestHeaders).contains("\"Authorization\":\"***\"", "\"Accept\":\"application/json\"");
	}

	@Test
	void emptyBodiesAreRecordedAsNull() {

		inboundRequestLogService.saveRequestLog(request, new byte[0], null, 204, new byte[0], RECEIVED_AT);

		assertThat(savedLog().getRequestBody()).isNull();
		assertThat(savedLog().getResponseBody()).isNull();
	}

	@Test
	void bodyLongerThanTheMaximumIsCut() {

		byte[] longBody = new byte[InboundRequestLogService.MAXIMUM_BODY_BYTES + 10];
		Arrays.fill(longBody, (byte) 'a');

		inboundRequestLogService.saveRequestLog(request, longBody, null, 200, null, RECEIVED_AT);

		assertThat(savedLog().getRequestBody()).hasSize(InboundRequestLogService.MAXIMUM_BODY_BYTES);
	}

	@Test
	void failureToWriteTheLogDoesNotBreakTheRequest() {

		when(inboundRequestLogRepository.save(any())).thenThrow(new IllegalStateException("database down"));

		assertThatCode(() -> inboundRequestLogService.saveRequestLog(request, null, null, 200, null, RECEIVED_AT)).doesNotThrowAnyException();
	}

	@Test
	void multipartSummaryIsStoredInsteadOfTheBody() {

		inboundRequestLogService.saveRequestLog(request, bytes("raw multipart"), "{\"parts\":[]}", 200, null, RECEIVED_AT);

		assertThat(savedLog().getRequestBody()).isEqualTo("{\"parts\":[]}");
	}

	@Test
	void requestThatIsNotMultipartHasNoSummary() {

		assertThat(inboundRequestLogService.summarizeMultipart(request)).isNull();
	}

	@Test
	void multipartRequestIsSummarizedPartByPartWithoutTheContent() {

		MockHttpServletRequest multipartRequest = new MockHttpServletRequest("POST", "/api/file/file-import");
		multipartRequest.setContentType("multipart/form-data; boundary=abc");
		MockPart file = new MockPart("file", "input.txt", bytes("{\"id\":\"secret-content\"}"));
		file.getHeaders().setContentType(MediaType.TEXT_PLAIN);
		multipartRequest.addPart(file);
		multipartRequest.addPart(new MockPart("comment", bytes("hello")));

		String summary = inboundRequestLogService.summarizeMultipart(multipartRequest);

		assertThat(summary).isEqualTo("{\"parts\":["
				+ "{\"name\":\"file\",\"fileName\":\"input.txt\",\"contentType\":\"text/plain\",\"sizeBytes\":23},"
				+ "{\"name\":\"comment\",\"fileName\":null,\"contentType\":null,\"sizeBytes\":5}]}");
		assertThat(summary).doesNotContain("secret-content");
	}

	@Test
	void springMultipartFilesAreSummarizedWhenTheContainerExposesNoParts() {

		MockMultipartHttpServletRequest multipartRequest = new MockMultipartHttpServletRequest();
		multipartRequest.setContentType("multipart/form-data; boundary=abc");
		multipartRequest.addFile(new MockMultipartFile("file", "input.txt", "text/plain", bytes("{\"id\":\"secret-content\"}")));

		String summary = inboundRequestLogService.summarizeMultipart(multipartRequest);

		assertThat(summary).isEqualTo("{\"parts\":["
				+ "{\"name\":\"file\",\"fileName\":\"input.txt\",\"contentType\":\"text/plain\",\"sizeBytes\":23}]}");
	}

	@Test
	void unreadablePartsGiveNoSummaryInsteadOfAnError() throws Exception {

		HttpServletRequest failingRequest = mock(HttpServletRequest.class);
		when(failingRequest.getContentType()).thenReturn("multipart/form-data; boundary=abc");
		when(failingRequest.getParts()).thenThrow(new ServletException("file too large"));

		assertThat(inboundRequestLogService.summarizeMultipart(failingRequest)).isNull();
	}

	private InboundRequestLog savedLog() {

		ArgumentCaptor<InboundRequestLog> savedLog = ArgumentCaptor.forClass(InboundRequestLog.class);
		verify(inboundRequestLogRepository, atLeastOnce()).save(savedLog.capture());
		return savedLog.getValue();
	}

	private static byte[] bytes(String text) {

		return text.getBytes(StandardCharsets.UTF_8);
	}
}
