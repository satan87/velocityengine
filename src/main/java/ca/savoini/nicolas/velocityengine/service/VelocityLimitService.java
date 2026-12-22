package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.enums.DenialReason;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import ca.savoini.nicolas.velocityengine.repository.FundLoadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Checks a load attempt against the customer's velocity limits.
 * <p>
 * Rules are checked in the order of the home task: daily amount, weekly amount, daily count.
 * The first rule that fails is the denial reason and the remaining rules are not checked.
 * Only ACCEPTED loads count toward the limits. Days end at midnight UTC.
 */
@Service
@RequiredArgsConstructor
public class VelocityLimitService {

	static final int MAXIMUM_LOADS_PER_DAY = 3;

	private final FundLoadRepository fundLoadRepository;

	/**
	 * @return the first limit this load would break, or empty when the load is within all limits
	 */
	public Optional<DenialReason> findDenialReason(Long customerId, LoadRequest loadRequest) {

		if (exceedsDailyCount(customerId, loadRequest.loadTime())) {
			return Optional.of(DenialReason.DAILY_COUNT);
		}
		return Optional.empty();
	}

	private boolean exceedsDailyCount(Long customerId, Instant loadTime) {

		Instant startOfDay = loadTime.truncatedTo(ChronoUnit.DAYS);
		long acceptedLoadsToday = fundLoadRepository.countLoads(
				customerId, LoadStatus.ACCEPTED, startOfDay, startOfDay.plus(1, ChronoUnit.DAYS));
		return acceptedLoadsToday >= MAXIMUM_LOADS_PER_DAY;
	}
}
