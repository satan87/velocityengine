package ca.savoini.nicolas.velocityengine.dto;

import java.math.BigDecimal;

/**
 * The limits that apply to one customer. All limits are inclusive.
 *
 * @param dailyAmountLimit  maximum total of accepted loads per UTC day
 * @param weeklyAmountLimit maximum total of accepted loads per week (Monday to Sunday UTC)
 * @param dailyCountLimit   maximum number of accepted loads per UTC day
 */
public record VelocityLimits(
		BigDecimal dailyAmountLimit,
		BigDecimal weeklyAmountLimit,
		int dailyCountLimit) {
}
