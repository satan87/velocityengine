package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.entity.VelocityLimitProfile;
import ca.savoini.nicolas.velocityengine.repository.VelocityLimitProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Reads all velocity limit profiles in one query. Callers load the snapshot once per request
 * and pass it along. No cache: a change to a profile applies from the next request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VelocityLimitProfileService {

	private static final String DEFAULT_PROFILE_CODE = "DEFAULT";

	private final VelocityLimitProfileRepository velocityLimitProfileRepository;

	@Transactional(readOnly = true)
	public VelocityLimitProfiles loadAll() {

		List<VelocityLimitProfile> profiles = velocityLimitProfileRepository.findAll();
		Map<Long, VelocityLimits> limitsByProfileId = profiles.stream()
				.collect(Collectors.toMap(VelocityLimitProfile::getId, VelocityLimitProfileService::toLimits));
		VelocityLimits defaultLimits = profiles.stream()
				.filter(profile -> DEFAULT_PROFILE_CODE.equals(profile.getProfileCode()))
				.findFirst()
				.map(VelocityLimitProfileService::toLimits)
				.orElseThrow(() -> new IllegalStateException("Velocity limit profile " + DEFAULT_PROFILE_CODE + " is missing"));
		log.debug("Velocity limit profiles loaded [profileCount={}]", profiles.size());
		return new VelocityLimitProfiles(defaultLimits, limitsByProfileId);
	}

	private static VelocityLimits toLimits(VelocityLimitProfile profile) {

		return new VelocityLimits(profile.getDailyAmountLimit(), profile.getWeeklyAmountLimit(), profile.getDailyCountLimit());
	}
}
