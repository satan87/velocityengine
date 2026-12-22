package ca.savoini.nicolas.velocityengine.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TracingFilterTest {

	private TracingFilter tracingFilter;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;
	private String traceIdDuringChain;
	private String spanIdDuringChain;

	@BeforeEach
	void setUp() {

		tracingFilter = new TracingFilter();
		request = new MockHttpServletRequest("POST", "/api/file/file-import");
		response = new MockHttpServletResponse();
	}

	@AfterEach
	void clearMdc() {

		MDC.clear();
	}

	@Test
	void incomingTraceIdIsKept() throws Exception {

		String incomingTraceId = UUID.randomUUID().toString();
		request.addHeader(TraceContext.TRACE_ID_HEADER, incomingTraceId);

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(traceIdDuringChain).isEqualTo(incomingTraceId);
		assertThat(response.getHeader(TraceContext.TRACE_ID_HEADER)).isEqualTo(incomingTraceId);
	}

	@Test
	void incomingTraceIdIsTrimmed() throws Exception {

		request.addHeader(TraceContext.TRACE_ID_HEADER, "  trace-1  ");

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(traceIdDuringChain).isEqualTo("trace-1");
	}

	@Test
	void missingTraceIdIsGeneratedAsUuidV7() throws Exception {

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(UUID.fromString(traceIdDuringChain).version()).isEqualTo(7);
		assertThat(response.getHeader(TraceContext.TRACE_ID_HEADER)).isEqualTo(traceIdDuringChain);
	}

	@Test
	void blankTraceIdIsReplacedByAGeneratedOne() throws Exception {

		request.addHeader(TraceContext.TRACE_ID_HEADER, "   ");

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(UUID.fromString(traceIdDuringChain).version()).isEqualTo(7);
	}

	@Test
	void tooLongTraceIdIsReplacedByAGeneratedOne() throws Exception {

		request.addHeader(TraceContext.TRACE_ID_HEADER, "x".repeat(37));

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(UUID.fromString(traceIdDuringChain).version()).isEqualTo(7);
	}

	@Test
	void spanIdIsAlwaysGeneratedAsUuidV7AndDiffersFromTraceId() throws Exception {

		request.addHeader(TraceContext.TRACE_ID_HEADER, "trace-1");

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(UUID.fromString(spanIdDuringChain).version()).isEqualTo(7);
		assertThat(spanIdDuringChain).isNotEqualTo(traceIdDuringChain);
		assertThat(response.getHeader(TraceContext.SPAN_ID_HEADER)).isEqualTo(spanIdDuringChain);
	}

	@Test
	void eachRequestGetsANewSpanId() throws Exception {

		tracingFilter.doFilter(request, response, capturingChain());
		String firstSpanId = spanIdDuringChain;

		tracingFilter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), capturingChain());

		assertThat(spanIdDuringChain).isNotEqualTo(firstSpanId);
	}

	@Test
	void mdcIsClearedAfterTheRequest() throws Exception {

		tracingFilter.doFilter(request, response, capturingChain());

		assertThat(MDC.get(TraceContext.TRACE_ID_KEY)).isNull();
		assertThat(MDC.get(TraceContext.SPAN_ID_KEY)).isNull();
	}

	@Test
	void mdcIsClearedWhenTheChainFails() {

		FilterChain failingChain = (chainRequest, chainResponse) -> {
			throw new ServletException("downstream failure");
		};

		assertThatThrownBy(() -> tracingFilter.doFilter(request, response, failingChain))
				.isInstanceOf(ServletException.class);
		assertThat(MDC.get(TraceContext.TRACE_ID_KEY)).isNull();
		assertThat(MDC.get(TraceContext.SPAN_ID_KEY)).isNull();
	}

	private FilterChain capturingChain() {

		return (chainRequest, chainResponse) -> {
			traceIdDuringChain = MDC.get(TraceContext.TRACE_ID_KEY);
			spanIdDuringChain = MDC.get(TraceContext.SPAN_ID_KEY);
		};
	}
}
