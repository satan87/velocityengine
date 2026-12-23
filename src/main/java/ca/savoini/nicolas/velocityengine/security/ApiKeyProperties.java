package ca.savoini.nicolas.velocityengine.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Objects;

/**
 * API key settings ({@code velocityengine.api-key.*} in {@code application.properties}).
 * <p>
 * Fails closed: the application does not start without a key or without a protected path,
 * so it can never run unprotected because of a missing setting.
 *
 * @param value                 the key callers must send; in production it comes from an environment variable
 * @param protectedPathPrefixes path prefixes that require the key, e.g. {@code /api/}
 */
@ConfigurationProperties(prefix = "velocityengine.api-key")
public record ApiKeyProperties(
		String value,
		List<String> protectedPathPrefixes) {

	public ApiKeyProperties {

		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("velocityengine.api-key.value must be set");
		}
		protectedPathPrefixes = List.copyOf(Objects.requireNonNullElse(protectedPathPrefixes, List.of()));
		if (protectedPathPrefixes.isEmpty()) {
			throw new IllegalArgumentException("velocityengine.api-key.protected-path-prefixes must list at least one prefix");
		}
	}

	/** True when a request to this path must carry the API key. */
	public boolean isProtected(String path) {

		return protectedPathPrefixes.stream().anyMatch(path::startsWith);
	}
}
