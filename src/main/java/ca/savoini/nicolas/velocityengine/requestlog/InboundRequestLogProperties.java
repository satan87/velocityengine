package ca.savoini.nicolas.velocityengine.requestlog;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Objects;

/**
 * Which request paths are recorded in {@code inbound_request_log}
 * ({@code velocityengine.request-log.*} in {@code application.properties}).
 * <p>
 * A request is recorded when its path starts with one of the included prefixes and with none of
 * the excluded prefixes. Paths are compared without the servlet context path.
 *
 * @param includedPathPrefixes path prefixes to record, e.g. {@code /api/}
 * @param excludedPathPrefixes path prefixes not to record, e.g. {@code /api/file/}
 */
@ConfigurationProperties(prefix = "velocityengine.request-log")
public record InboundRequestLogProperties(
		List<String> includedPathPrefixes,
		List<String> excludedPathPrefixes) {

	public InboundRequestLogProperties {

		includedPathPrefixes = List.copyOf(Objects.requireNonNullElse(includedPathPrefixes, List.of()));
		excludedPathPrefixes = List.copyOf(Objects.requireNonNullElse(excludedPathPrefixes, List.of()));
	}

	/** True when a request to this path is recorded. */
	public boolean isRecorded(String path) {

		return includedPathPrefixes.stream().anyMatch(path::startsWith)
				&& excludedPathPrefixes.stream().noneMatch(path::startsWith);
	}
}
