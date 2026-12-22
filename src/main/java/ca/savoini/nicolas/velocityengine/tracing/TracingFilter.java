package ca.savoini.nicolas.velocityengine.tracing;

import com.github.f4b6a3.uuid.UuidCreator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Runs once per inbound HTTP request, before anything else:
 * <ol>
 *   <li>reuses the {@code trace_id} header when present and valid, otherwise generates a new trace id;</li>
 *   <li>always generates a new span id for this application;</li>
 *   <li>puts both in the logging MDC and echoes them as response headers.</li>
 * </ol>
 * Both values are UUID v7, generated with uuid-creator.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TracingFilter extends OncePerRequestFilter {

	private static final int MAXIMUM_TRACE_ID_LENGTH = 36;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		String traceId = resolveTraceId(request.getHeader(TraceContext.TRACE_ID_HEADER));
		String spanId = UuidCreator.getTimeOrderedEpoch().toString();
		MDC.put(TraceContext.TRACE_ID_KEY, traceId);
		MDC.put(TraceContext.SPAN_ID_KEY, spanId);
		response.setHeader(TraceContext.TRACE_ID_HEADER, traceId);
		response.setHeader(TraceContext.SPAN_ID_HEADER, spanId);
		try {
			filterChain.doFilter(request, response);
		} finally {
			MDC.remove(TraceContext.TRACE_ID_KEY);
			MDC.remove(TraceContext.SPAN_ID_KEY);
		}
	}

	private String resolveTraceId(String headerValue) {

		if (headerValue == null || headerValue.isBlank()) {
			return UuidCreator.getTimeOrderedEpoch().toString();
		}
		String traceId = headerValue.trim();
		if (traceId.length() > MAXIMUM_TRACE_ID_LENGTH) {
			log.warn("Incoming trace id too long, generating a new one [length={}, maximumLength={}]",
					traceId.length(), MAXIMUM_TRACE_ID_LENGTH);
			return UuidCreator.getTimeOrderedEpoch().toString();
		}
		return traceId;
	}
}
