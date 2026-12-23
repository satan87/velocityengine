package ca.savoini.nicolas.velocityengine.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Number and total amount of a customer's loads over a time window.
 *
 * @param loadCount  number of loads in the window
 * @param loadAmount total amount of the loads in the window, zero when there is none
 */
public record LoadTotals(
		Long loadCount,
		BigDecimal loadAmount) {

	public LoadTotals {

		loadAmount = Objects.requireNonNullElse(loadAmount, BigDecimal.ZERO);
	}
}
