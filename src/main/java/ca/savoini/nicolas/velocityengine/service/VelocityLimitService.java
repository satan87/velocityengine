package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadTotals;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.enums.DenialReason;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import ca.savoini.nicolas.velocityengine.repository.FundLoadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
		LoadTotals acceptedToday = fundLoadRepository.findLoadTotals(customerId, LoadStatus.ACCEPTED,
				startOfDay, startOfDay.plus(1, ChronoUnit.DAYS));
		if (exceedsDailyAmount(acceptedToday, loadRequest.loadAmount(), limits.dailyAmountLimit())) {
			return Optional.of(DenialReason.DAILY_AMOUNT);
		}
		// Weekly amount check goes here, between daily amount and daily count.
		if (exceedsDailyCount(acceptedToday, limits.dailyCountLimit())) {
			return Optional.of(DenialReason.DAILY_COUNT);
		}
		return Optional.empty();
	}

	private static boolean exceedsDailyAmount(LoadTotals acceptedToday, BigDecimal loadAmount, BigDecimal dailyAmountLimit) {

		return acceptedToday.loadAmount().add(loadAmount).compareTo(dailyAmountLimit) > 0;
	}

	private static boolean exceedsDailyCount(LoadTotals acceptedToday, int dailyCountLimit) {

		return acceptedToday.loadCount() >= dailyCountLimit;
	}
}
