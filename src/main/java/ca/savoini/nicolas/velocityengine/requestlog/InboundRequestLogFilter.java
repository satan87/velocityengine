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
 * and span ids are available. The recorded paths come from {@link InboundRequestLogProperties}
 * (by default {@code /api/**}, file import included).
 * <p>
 * Multipart requests (file import): the raw body is never read here, since reading it would leave
 * nothing for the container to parse into parts. A summary of the parts is logged instead, taken
 * before the request is handled: the container parses the parts once and caches them, and Spring
 * deletes the uploaded temporary files at the end of the request, before this filter finishes.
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
		String multipartSummary = inboundRequestLogService.summarizeMultipart(request);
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
			inboundRequestLogService.saveRequestLog(request, requestWrapper.getContentAsByteArray(), multipartSummary,
					responseStatus, responseWrapper.getContentAsByteArray(), receivedAt);
			responseWrapper.copyBodyToResponse();
		}
	}
}
