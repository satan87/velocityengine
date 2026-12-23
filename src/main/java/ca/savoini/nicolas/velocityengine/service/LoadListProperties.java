package ca.savoini.nicolas.velocityengine.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the load list API ({@code velocityengine.load-list.*} in {@code application.properties}).
 *
 * @param maximumLoads maximum number of loads in one call; must be positive
 */
@ConfigurationProperties(prefix = "velocityengine.load-list")
public record LoadListProperties(
		int maximumLoads) {

	public LoadListProperties {

		if (maximumLoads <= 0) {
			throw new IllegalArgumentException("velocityengine.load-list.maximum-loads must be positive: " + maximumLoads);
		}
	}
}
