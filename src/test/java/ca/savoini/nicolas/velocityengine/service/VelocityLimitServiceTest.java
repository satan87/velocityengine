package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadTotals;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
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
	private static final VelocityLimits LIMITS = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3);

	@Mock
	private FundLoadRepository fundLoadRepository;

	@InjectMocks
	private VelocityLimitService velocityLimitService;

	@Test
	void loadIsWithinLimitsWhenFewerThanThreeAcceptedLoadsToday() {

		givenAcceptedToday(2L, "200.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T12:00:00Z"), LIMITS)).isEmpty();
	}

	@Test
	void fourthLoadOfTheDayIsDeniedForDailyCount() {

		givenAcceptedToday(3L, "300.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T12:00:00Z"), LIMITS))
				.contains(DenialReason.DAILY_COUNT);
	}

	@Test
	void dailyTotalsUseTheUtcDayOfTheLoad() {

		givenAcceptedToday(0L, null);

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T23:59:59Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-03T00:00:00Z"), Instant.parse("2000-01-04T00:00:00Z"));
	}

	@Test
	void loadAtMidnightBelongsToTheNewDay() {

		givenAcceptedToday(0L, null);

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-04T00:00:00Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-04T00:00:00Z"), Instant.parse("2000-01-05T00:00:00Z"));
	}

	@Test
	void dailyCountLimitComesFromTheProfile() {

		VelocityLimits twoLoadsPerDay = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 2);
		givenAcceptedToday(2L, "200.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadAt("2000-01-03T12:00:00Z"), twoLoadsPerDay))
				.contains(DenialReason.DAILY_COUNT);
	}

	@Test
	void loadReachingExactlyTheDailyAmountLimitIsAccepted() {

		givenAcceptedToday(1L, "4900.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-03T12:00:00Z"), LIMITS)).isEmpty();
	}

	@Test
	void loadGoingOverTheDailyAmountLimitIsDenied() {

		givenAcceptedToday(1L, "4900.01");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-03T12:00:00Z"), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	@Test
	void firstLoadOfTheDayOverTheDailyAmountLimitIsDenied() {

		givenAcceptedToday(0L, null);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("5000.01", "2000-01-03T12:00:00Z"), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	@Test
	void dailyAmountLimitComesFromTheProfile() {

		VelocityLimits thousandPerDay = new VelocityLimits(new BigDecimal("1000.00"), new BigDecimal("20000.00"), 3);
		givenAcceptedToday(0L, null);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("1000.01", "2000-01-03T12:00:00Z"), thousandPerDay))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	@Test
	void dailyAmountIsReportedBeforeDailyCountWhenBothFail() {

		givenAcceptedToday(3L, "4950.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-03T12:00:00Z"), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	private void givenAcceptedToday(Long loadCount, String loadAmount) {

		BigDecimal amount = loadAmount == null ? null : new BigDecimal(loadAmount);
		when(fundLoadRepository.findLoadTotals(eq(CUSTOMER_ID), eq(LoadStatus.ACCEPTED), any(), any()))
				.thenReturn(new LoadTotals(loadCount, amount));
	}

	private static LoadRequest loadAt(String time) {

		return loadOf("100.00", time);
	}

	private static LoadRequest loadOf(String amount, String time) {

		return new LoadRequest("1", "528", new BigDecimal(amount), Instant.parse(time));
	}
}
