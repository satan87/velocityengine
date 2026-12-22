package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.enums.DenialReason;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import ca.savoini.nicolas.velocityengine.repository.FundLoadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VelocityLimitServiceTest {

	private static final Long CUSTOMER_ID = 10L;

	@Mock
	private FundLoadRepository fundLoadRepository;

	@InjectMocks
	private VelocityLimitService velocityLimitService;

	@Test
	void loadIsWithinLimitsWhenFewerThanThreeAcceptedLoadsToday() {

		when(fundLoadRepository.countLoads(eq(CUSTOMER_ID), eq(LoadStatus.ACCEPTED), any(), any())).thenReturn(2L);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T12:00:00Z"))).isEmpty();
	}

	@Test
	void fourthLoadOfTheDayIsDeniedForDailyCount() {

		when(fundLoadRepository.countLoads(eq(CUSTOMER_ID), eq(LoadStatus.ACCEPTED), any(), any())).thenReturn(3L);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T12:00:00Z")))
				.contains(DenialReason.DAILY_COUNT);
	}

	@Test
	void dailyCountUsesTheUtcDayOfTheLoad() {

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T23:59:59Z"));

		verify(fundLoadRepository).countLoads(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-03T00:00:00Z"), Instant.parse("2000-01-04T00:00:00Z"));
	}

	@Test
	void loadAtMidnightBelongsToTheNewDay() {

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-04T00:00:00Z"));

		verify(fundLoadRepository).countLoads(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-04T00:00:00Z"), Instant.parse("2000-01-05T00:00:00Z"));
	}

	private static LoadRequest loadAt(String time) {

		return new LoadRequest("1", "528", new BigDecimal("100.00"), Instant.parse(time));
	}
}
