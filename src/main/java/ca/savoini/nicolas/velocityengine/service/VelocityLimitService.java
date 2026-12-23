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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;

/**
 * Checks a load attempt against the customer's velocity limits.
 * <p>
 * Rules are checked in the order of the home task: daily amount, weekly amount, daily count.
 * The first rule that fails is the denial reason and the remaining rules are not checked.
 * Only ACCEPTED loads count toward the limits. Days end at midnight UTC; weeks start Monday 00:00 UTC.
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
		if (exceedsWeeklyAmount(customerId, loadRequest, limits.weeklyAmountLimit())) {
			return Optional.of(DenialReason.WEEKLY_AMOUNT);
		}
		if (exceedsDailyCount(acceptedToday, limits.dailyCountLimit())) {
			return Optional.of(DenialReason.DAILY_COUNT);
		}
		return Optional.empty();
	}

	private static boolean exceedsDailyAmount(LoadTotals acceptedToday, BigDecimal loadAmount, BigDecimal dailyAmountLimit) {

		return acceptedToday.loadAmount().add(loadAmount).compareTo(dailyAmountLimit) > 0;
	}

	private boolean exceedsWeeklyAmount(Long customerId, LoadRequest loadRequest, BigDecimal weeklyAmountLimit) {

		Instant startOfWeek = startOfWeek(loadRequest.loadTime());
		LoadTotals acceptedThisWeek = fundLoadRepository.findLoadTotals(customerId, LoadStatus.ACCEPTED,
				startOfWeek, startOfWeek.plus(7, ChronoUnit.DAYS));
		return acceptedThisWeek.loadAmount().add(loadRequest.loadAmount()).compareTo(weeklyAmountLimit) > 0;
	}

	/** Monday 00:00 UTC of the week the given instant belongs to. */
	private static Instant startOfWeek(Instant loadTime) {

		return LocalDate.ofInstant(loadTime, ZoneOffset.UTC)
				.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
				.atStartOfDay(ZoneOffset.UTC)
				.toInstant();
	}

	private static boolean exceedsDailyCount(LoadTotals acceptedToday, int dailyCountLimit) {

		return acceptedToday.loadCount() >= dailyCountLimit;
	}
}
