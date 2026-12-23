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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VelocityLimitServiceTest {

	private static final Long CUSTOMER_ID = 10L;
	private static final VelocityLimits LIMITS = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3);

	/** Wednesday 2000-01-05: its day is [01-05, 01-06) and its week is [Monday 01-03, Monday 01-10). */
	private static final String WEDNESDAY_NOON = "2000-01-05T12:00:00Z";
	private static final Instant START_OF_DAY = Instant.parse("2000-01-05T00:00:00Z");
	private static final Instant START_OF_NEXT_DAY = Instant.parse("2000-01-06T00:00:00Z");
	private static final Instant START_OF_WEEK = Instant.parse("2000-01-03T00:00:00Z");
	private static final Instant START_OF_NEXT_WEEK = Instant.parse("2000-01-10T00:00:00Z");

	@Mock
	private FundLoadRepository fundLoadRepository;

	@InjectMocks
	private VelocityLimitService velocityLimitService;

	// Daily count

	@Test
	void loadIsWithinLimitsWhenFewerThanThreeAcceptedLoadsToday() {

		givenAcceptedToday(2L, "200.00");
		givenAcceptedThisWeek("200.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS)).isEmpty();
	}

	@Test
	void fourthLoadOfTheDayIsDeniedForDailyCount() {

		givenAcceptedToday(3L, "300.00");
		givenAcceptedThisWeek("300.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.DAILY_COUNT);
	}

	@Test
	void dailyCountLimitComesFromTheProfile() {

		VelocityLimits twoLoadsPerDay = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 2);
		givenAcceptedToday(2L, "200.00");
		givenAcceptedThisWeek("200.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), twoLoadsPerDay))
				.contains(DenialReason.DAILY_COUNT);
	}

	// Daily window

	@Test
	void dailyTotalsUseTheUtcDayOfTheLoad() {

		givenNoAcceptedLoads();

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-03T23:59:59Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-03T00:00:00Z"), Instant.parse("2000-01-04T00:00:00Z"));
	}

	@Test
	void loadAtMidnightBelongsToTheNewDay() {

		givenNoAcceptedLoads();

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-04T00:00:00Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-04T00:00:00Z"), Instant.parse("2000-01-05T00:00:00Z"));
	}

	// Daily amount

	@Test
	void loadReachingExactlyTheDailyAmountLimitIsAccepted() {

		givenAcceptedToday(1L, "4900.00");
		givenAcceptedThisWeek("4900.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS)).isEmpty();
	}

	@Test
	void loadGoingOverTheDailyAmountLimitIsDenied() {

		givenAcceptedToday(1L, "4900.01");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	@Test
	void firstLoadOfTheDayOverTheDailyAmountLimitIsDenied() {

		givenAcceptedToday(0L, null);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("5000.01", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	@Test
	void dailyAmountLimitComesFromTheProfile() {

		VelocityLimits thousandPerDay = new VelocityLimits(new BigDecimal("1000.00"), new BigDecimal("20000.00"), 3);
		givenAcceptedToday(0L, null);

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("1000.01", WEDNESDAY_NOON), thousandPerDay))
				.contains(DenialReason.DAILY_AMOUNT);
	}

	// Weekly amount

	@Test
	void loadReachingExactlyTheWeeklyAmountLimitIsAccepted() {

		givenAcceptedToday(0L, null);
		givenAcceptedThisWeek("19900.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS)).isEmpty();
	}

	@Test
	void loadGoingOverTheWeeklyAmountLimitIsDenied() {

		givenAcceptedToday(0L, null);
		givenAcceptedThisWeek("19900.01");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.WEEKLY_AMOUNT);
	}

	@Test
	void weeklyAmountLimitComesFromTheProfile() {

		VelocityLimits thousandPerWeek = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("1000.00"), 3);
		givenAcceptedToday(0L, null);
		givenAcceptedThisWeek("950.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), thousandPerWeek))
				.contains(DenialReason.WEEKLY_AMOUNT);
	}

	// Weekly window

	@Test
	void weekStartsOnMondayUtc() {

		givenNoAcceptedLoads();

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-09T23:59:59Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED, START_OF_WEEK, START_OF_NEXT_WEEK);
	}

	@Test
	void loadOnMondayAtMidnightBelongsToTheNewWeek() {

		givenNoAcceptedLoads();

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2000-01-10T00:00:00Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2000-01-10T00:00:00Z"), Instant.parse("2000-01-17T00:00:00Z"));
	}

	@Test
	void weekCanSpanTwoMonthsAndTwoYears() {

		givenNoAcceptedLoads();

		velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", "2027-01-01T00:00:00Z"), LIMITS);

		verify(fundLoadRepository).findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED,
				Instant.parse("2026-12-28T00:00:00Z"), Instant.parse("2027-01-04T00:00:00Z"));
	}

	// Rule order: daily amount, weekly amount, daily count

	@Test
	void dailyAmountIsCheckedFirstAndStopsTheChecks() {

		givenAcceptedToday(3L, "4950.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.DAILY_AMOUNT);
		verify(fundLoadRepository, never()).findLoadTotals(any(), any(), eq(START_OF_WEEK), any());
	}

	@Test
	void weeklyAmountIsReportedBeforeDailyCountWhenBothFail() {

		givenAcceptedToday(3L, "300.00");
		givenAcceptedThisWeek("19950.00");

		assertThat(velocityLimitService.findDenialReason(CUSTOMER_ID, loadOf("100.00", WEDNESDAY_NOON), LIMITS))
				.contains(DenialReason.WEEKLY_AMOUNT);
	}

	private void givenAcceptedToday(Long loadCount, String loadAmount) {

		when(fundLoadRepository.findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED, START_OF_DAY, START_OF_NEXT_DAY))
				.thenReturn(new LoadTotals(loadCount, toAmount(loadAmount)));
	}

	private void givenAcceptedThisWeek(String loadAmount) {

		when(fundLoadRepository.findLoadTotals(CUSTOMER_ID, LoadStatus.ACCEPTED, START_OF_WEEK, START_OF_NEXT_WEEK))
				.thenReturn(new LoadTotals(1L, toAmount(loadAmount)));
	}

	private void givenNoAcceptedLoads() {

		when(fundLoadRepository.findLoadTotals(eq(CUSTOMER_ID), eq(LoadStatus.ACCEPTED), any(), any()))
				.thenReturn(new LoadTotals(0L, null));
	}

	private static BigDecimal toAmount(String loadAmount) {

		return loadAmount == null ? null : new BigDecimal(loadAmount);
	}

	private static LoadRequest loadOf(String amount, String time) {

		return new LoadRequest("1", "528", new BigDecimal(amount), Instant.parse(time));
	}
}
