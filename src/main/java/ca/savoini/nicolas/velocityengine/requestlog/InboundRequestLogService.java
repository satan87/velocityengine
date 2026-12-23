package ca.savoini.nicolas.velocityengine.requestlog;

import ca.savoini.nicolas.velocityengine.entity.InboundRequestLog;
import ca.savoini.nicolas.velocityengine.repository.InboundRequestLogRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.WebUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes one {@code inbound_request_log} row per API call.
 * <p>
 * Never breaks the request: a failure to write the log is logged as an error and swallowed.
 * Sensitive headers are masked; bodies are cut at {@link #MAXIMUM_BODY_BYTES}; a multipart request
 * (file import) is stored as a summary of its parts, never as the file content.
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

	/**
	 * @param requestBody      the request body as read by the application (JSON calls)
	 * @param multipartSummary summary of the parts of a multipart request, stored instead of the body; null otherwise
	 */
	public void saveRequestLog(HttpServletRequest request, byte[] requestBody, String multipartSummary,
							   int responseStatus, byte[] responseBody, Instant receivedAt) {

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
					.requestBody(multipartSummary != null ? multipartSummary : toText(requestBody))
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

	/**
	 * Summary of a multipart request's parts, as JSON, e.g.
	 * {@code {"parts":[{"name":"file","fileName":"input.txt","contentType":"text/plain","sizeBytes":90347}]}}.
	 * The parts are read from the container (parsed once and cached), or from Spring's multipart files
	 * when the container exposes none (MockMvc); never from the raw body.
	 *
	 * @return the summary, or null when the request is not multipart or its parts cannot be read
	 * (for example a file over the size limit: the request then fails later with its own error)
	 */
	public String summarizeMultipart(HttpServletRequest request) {

		if (!isMultipart(request)) {
			return null;
		}
		try {
			List<Map<String, Object>> parts = summarizeServletParts(request);
			if (parts.isEmpty()) {
				parts = summarizeMultipartFiles(request);
			}
			return jsonMapper.writeValueAsString(Map.of("parts", parts));
		} catch (IOException | ServletException | RuntimeException exception) {
			log.warn("Multipart summary not available [urlPath={}, message={}]",
					request.getRequestURI(), exception.getMessage());
			return null;
		}
	}

	private static boolean isMultipart(HttpServletRequest request) {

		String contentType = request.getContentType();
		return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/");
	}

	/** Parts parsed by the servlet container (Tomcat). */
	private static List<Map<String, Object>> summarizeServletParts(HttpServletRequest request) throws IOException, ServletException {

		List<Map<String, Object>> parts = new ArrayList<>();
		for (Part part : request.getParts()) {
			parts.add(summarizePart(part.getName(), part.getSubmittedFileName(), part.getContentType(), part.getSize()));
		}
		return parts;
	}

	/**
	 * Files of a request that is already a Spring {@link MultipartHttpServletRequest} and exposes no
	 * servlet parts, as with MockMvc in tests. On a real server the container parts are used.
	 */
	private static List<Map<String, Object>> summarizeMultipartFiles(HttpServletRequest request) {

		MultipartHttpServletRequest multipartRequest = WebUtils.getNativeRequest(request, MultipartHttpServletRequest.class);
		if (multipartRequest == null) {
			return List.of();
		}
		List<Map<String, Object>> parts = new ArrayList<>();
		for (List<MultipartFile> files : multipartRequest.getMultiFileMap().values()) {
			for (MultipartFile file : files) {
				parts.add(summarizePart(file.getName(), file.getOriginalFilename(), file.getContentType(), file.getSize()));
			}
		}
		return parts;
	}

	private static Map<String, Object> summarizePart(String name, String fileName, String contentType, long sizeBytes) {

		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put("name", name);
		summary.put("fileName", fileName);
		summary.put("contentType", contentType);
		summary.put("sizeBytes", sizeBytes);
		return summary;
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
