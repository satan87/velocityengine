package ca.savoini.nicolas.velocityengine.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Rejects API calls without a valid {@code X-Api-Key} header with 401 and an empty body: nothing
 * tells the caller whether the path exists or what is missing.
 * <p>
 * Runs after the tracing and request-log filters, so a rejected call still has a trace id and an
 * {@code inbound_request_log} row (the key itself is masked there). The key is compared in
 * constant time, so the comparison time does not reveal how much of the key matched.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class ApiKeyFilter extends OncePerRequestFilter {

	public static final String API_KEY_HEADER = "X-Api-Key";

	private final ApiKeyProperties apiKeyProperties;

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {

		String path = request.getRequestURI().substring(request.getContextPath().length());
		return !apiKeyProperties.isProtected(path);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		if (!isValid(request.getHeader(API_KEY_HEADER))) {
			log.warn("Request rejected, missing or invalid API key [httpMethod={}, urlPath={}]",
					request.getMethod(), request.getRequestURI());
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			return;
		}
		filterChain.doFilter(request, response);
	}

	private boolean isValid(String apiKey) {

		if (apiKey == null) {
			return false;
		}
		return MessageDigest.isEqual(apiKey.getBytes(StandardCharsets.UTF_8),
				apiKeyProperties.value().getBytes(StandardCharsets.UTF_8));
	}
}
