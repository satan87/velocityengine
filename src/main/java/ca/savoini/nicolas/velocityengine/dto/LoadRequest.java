package ca.savoini.nicolas.velocityengine.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A validated load attempt, independent of where it came from (file line, API call).
 *
 * @param loadId     load identifier from the payload
 * @param customerId external customer identifier from the payload
 * @param loadAmount amount to load, positive, at most 2 decimals
 * @param loadTime   time of the load attempt (UTC)
 */
public record LoadRequest(
		String loadId,
		String customerId,
		BigDecimal loadAmount,
		Instant loadTime) {
}
