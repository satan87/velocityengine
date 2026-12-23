package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.entity.VelocityLimitProfile;
import ca.savoini.nicolas.velocityengine.repository.VelocityLimitProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VelocityLimitProfileServiceTest {

	@Mock
	private VelocityLimitProfileRepository velocityLimitProfileRepository;

	@InjectMocks
	private VelocityLimitProfileService velocityLimitProfileService;

	@Test
	void allProfilesAreLoadedInOneQuery() {

		when(velocityLimitProfileRepository.findAll()).thenReturn(List.of(
				profile(1L, "DEFAULT", "5000.00", "20000.00", 3),
				profile(2L, "PREMIUM", "10000.00", "50000.00", 5)));

		VelocityLimitProfiles profiles = velocityLimitProfileService.loadAll();

		verify(velocityLimitProfileRepository, times(1)).findAll();
		assertThat(profiles.limitsFor(2L)).isEqualTo(new VelocityLimits(new BigDecimal("10000.00"), new BigDecimal("50000.00"), 5));
	}

	@Test
	void defaultLimitsComeFromTheDefaultProfile() {

		when(velocityLimitProfileRepository.findAll()).thenReturn(List.of(
				profile(2L, "PREMIUM", "10000.00", "50000.00", 5),
				profile(1L, "DEFAULT", "5000.00", "20000.00", 3)));

		VelocityLimitProfiles profiles = velocityLimitProfileService.loadAll();

		assertThat(profiles.limitsFor(null)).isEqualTo(new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3));
	}

	@Test
	void missingDefaultProfileFails() {

		when(velocityLimitProfileRepository.findAll()).thenReturn(List.of(profile(2L, "PREMIUM", "10000.00", "50000.00", 5)));

		assertThatThrownBy(() -> velocityLimitProfileService.loadAll())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("DEFAULT");
	}

	private static VelocityLimitProfile profile(Long id, String profileCode, String dailyAmount, String weeklyAmount, int dailyCount) {

		return VelocityLimitProfile.builder()
				.id(id)
				.profileCode(profileCode)
				.dailyAmountLimit(new BigDecimal(dailyAmount))
				.weeklyAmountLimit(new BigDecimal(weeklyAmount))
				.dailyCountLimit(dailyCount)
				.build();
	}
}
