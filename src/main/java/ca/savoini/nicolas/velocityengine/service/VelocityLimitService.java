package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.enums.DenialReason;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import ca.savoini.nicolas.velocityengine.repository.FundLoadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/**
 * Checks a load attempt against the customer's velocity limits.
 * <p>
 * Rules are checked in the order of the home task: daily amount, weekly amount, daily count.
 * The first rule that fails is the denial reason and the remaining rules are not checked.
 * Only ACCEPTED loads count toward the limits. Days end at midnight UTC.
 * Limit values come from the customer's velocity limit profile.
 */
@Service
@RequiredArgsConstructor
public class VelocityLimitService {

	private final FundLoadRepository fundLoadRepository;

	/**
	 * @param limits the limits of the customer's velocity limit profile
	 * @return the first limit this load would break, or empty when the load is within all limits
	 */
	public Optional<DenialReason> findDenialReason(Long customerId, LoadRequest loadRequest, VelocityLimits limits) {

		Instant startOfDay = loadRequest.loadTime().truncatedTo(ChronoUnit.DAYS);
		Instant startOfNextDay = startOfDay.plus(1, ChronoUnit.DAYS);
		if (exceedsDailyAmount(customerId, loadRequest.loadAmount(), startOfDay, startOfNextDay, limits.dailyAmountLimit())) {
			return Optional.of(DenialReason.DAILY_AMOUNT);
		}
		// Weekly amount check goes here, between daily amount and daily count.
		if (exceedsDailyCount(customerId, startOfDay, startOfNextDay, limits.dailyCountLimit())) {
			return Optional.of(DenialReason.DAILY_COUNT);
		}
		return Optional.empty();
	}

	private boolean exceedsDailyAmount(Long customerId, BigDecimal loadAmount, Instant startOfDay, Instant startOfNextDay,
									   BigDecimal dailyAmountLimit) {

		BigDecimal acceptedAmountToday = Objects.requireNonNullElse(
				fundLoadRepository.sumLoadAmounts(customerId, LoadStatus.ACCEPTED, startOfDay, startOfNextDay), BigDecimal.ZERO);
		return acceptedAmountToday.add(loadAmount).compareTo(dailyAmountLimit) > 0;
	}

	private boolean exceedsDailyCount(Long customerId, Instant startOfDay, Instant startOfNextDay, int dailyCountLimit) {

		long acceptedLoadsToday = fundLoadRepository.countLoads(customerId, LoadStatus.ACCEPTED, startOfDay, startOfNextDay);
		return acceptedLoadsToday >= dailyCountLimit;
	}
}
