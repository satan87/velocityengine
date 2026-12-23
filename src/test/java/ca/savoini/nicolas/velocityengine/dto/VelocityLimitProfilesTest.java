package ca.savoini.nicolas.velocityengine.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VelocityLimitProfilesTest {

	private static final VelocityLimits DEFAULT_LIMITS = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3);
	private static final VelocityLimits PREMIUM_LIMITS = new VelocityLimits(new BigDecimal("10000.00"), new BigDecimal("50000.00"), 5);
	private static final VelocityLimitProfiles PROFILES = new VelocityLimitProfiles(DEFAULT_LIMITS, Map.of(1L, DEFAULT_LIMITS, 2L, PREMIUM_LIMITS));

	@Test
	void customerWithoutProfileGetsDefaultLimits() {

		assertThat(PROFILES.limitsFor(null)).isEqualTo(DEFAULT_LIMITS);
	}

	@Test
	void customerWithProfileGetsItsProfileLimits() {

		assertThat(PROFILES.limitsFor(2L)).isEqualTo(PREMIUM_LIMITS);
	}

	@Test
	void unknownProfileFails() {

		assertThatThrownBy(() -> PROFILES.limitsFor(99L))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("99");
	}

	@Test
	void snapshotIsNotChangedByLaterChangesToTheSourceMap() {

		Map<Long, VelocityLimits> source = new HashMap<>(Map.of(2L, PREMIUM_LIMITS));
		VelocityLimitProfiles profiles = new VelocityLimitProfiles(DEFAULT_LIMITS, source);

		source.remove(2L);

		assertThat(profiles.limitsFor(2L)).isEqualTo(PREMIUM_LIMITS);
	}
}
