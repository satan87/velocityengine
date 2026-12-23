package ca.savoini.nicolas.velocityengine.requestlog;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.time.Instant;

/**
 * Records API calls in {@code inbound_request_log}: one row per request, written once the
 * request has completed (request, response, duration).
 * <p>
 * Runs right after {@link ca.savoini.nicolas.velocityengine.tracing.TracingFilter}, so the trace
 * and span ids are available. The recorded paths come from {@link InboundRequestLogProperties}:
 * by default {@code /api/**}, except the file import ({@code /api/file/**}), which is not logged yet.
 */
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class InboundRequestLogFilter extends OncePerRequestFilter {

	private final InboundRequestLogService inboundRequestLogService;
	private final InboundRequestLogProperties inboundRequestLogProperties;

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {

		String path = request.getRequestURI().substring(request.getContextPath().length());
		return !inboundRequestLogProperties.isRecorded(path);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		Instant receivedAt = Instant.now();
		ContentCachingRequestWrapper requestWrapper = new ContentCachingRequestWrapper(request, InboundRequestLogService.MAXIMUM_BODY_BYTES);
		ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
		boolean failed = false;
		try {
			filterChain.doFilter(requestWrapper, responseWrapper);
		} catch (IOException | ServletException | RuntimeException exception) {
			failed = true;
			throw exception;
		} finally {
			int responseStatus = failed ? HttpStatus.INTERNAL_SERVER_ERROR.value() : responseWrapper.getStatus();
			inboundRequestLogService.saveRequestLog(request, requestWrapper.getContentAsByteArray(),
					responseStatus, responseWrapper.getContentAsByteArray(), receivedAt);
			responseWrapper.copyBodyToResponse();
		}
	}
}
