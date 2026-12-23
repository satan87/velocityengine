package ca.savoini.nicolas.velocityengine.requestlog;

import ca.savoini.nicolas.velocityengine.entity.InboundRequestLog;
import ca.savoini.nicolas.velocityengine.repository.InboundRequestLogRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes one {@code inbound_request_log} row per API call.
 * <p>
 * Never breaks the request: a failure to write the log is logged as an error and swallowed.
 * Sensitive headers are masked; bodies are cut at {@link #MAXIMUM_BODY_BYTES}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InboundRequestLogService {

	public static final int MAXIMUM_BODY_BYTES = 64 * 1024;
	private static final String MASKED_VALUE = "***";
	private static final Set<String> SENSITIVE_HEADERS = Set.of("authorization", "proxy-authorization", "cookie", "x-api-key");

	private final InboundRequestLogRepository inboundRequestLogRepository;
	private final JsonMapper jsonMapper;

	public void saveRequestLog(HttpServletRequest request, byte[] requestBody, int responseStatus, byte[] responseBody, Instant receivedAt) {

		try {
			Instant completedAt = Instant.now();
			inboundRequestLogRepository.save(InboundRequestLog.builder()
					.traceId(TraceContext.currentTraceId())
					.spanId(TraceContext.currentSpanId())
					.httpMethod(request.getMethod())
					.urlPath(request.getRequestURI())
					.queryString(request.getQueryString())
					.contentType(request.getContentType())
					.clientIp(request.getRemoteAddr())
					.requestHeaders(toJson(maskedHeaders(request)))
					.requestBody(toText(requestBody))
					.responseStatus((short) responseStatus)
					.responseBody(toText(responseBody))
					.receivedAt(receivedAt)
					.completedAt(completedAt)
					.durationMs(Duration.between(receivedAt, completedAt).toMillis())
					.build());
		} catch (RuntimeException exception) {
			log.error("Inbound request log not written [httpMethod={}, urlPath={}, responseStatus={}]",
					request.getMethod(), request.getRequestURI(), responseStatus, exception);
		}
	}

	/** Header name to value (several values joined with ", "), sensitive values masked. */
	private Map<String, String> maskedHeaders(HttpServletRequest request) {

		Map<String, String> headers = new LinkedHashMap<>();
		for (String headerName : Collections.list(request.getHeaderNames())) {
			String value = SENSITIVE_HEADERS.contains(headerName.toLowerCase(Locale.ROOT))
					? MASKED_VALUE
					: String.join(", ", Collections.list(request.getHeaders(headerName)));
			headers.put(headerName, value);
		}
		return headers;
	}

	private String toJson(Map<String, String> headers) {

		return jsonMapper.writeValueAsString(headers);
	}

	/** Body as UTF-8 text, cut at the maximum size; null when empty. */
	private static String toText(byte[] body) {

		if (body == null || body.length == 0) {
			return null;
		}
		return new String(body, 0, Math.min(body.length, MAXIMUM_BODY_BYTES), StandardCharsets.UTF_8);
	}
}
