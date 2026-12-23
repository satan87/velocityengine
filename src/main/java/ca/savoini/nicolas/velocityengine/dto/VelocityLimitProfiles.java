package ca.savoini.nicolas.velocityengine.dto;

import java.util.Map;

/**
 * Snapshot of every velocity limit profile, read once from the database and reused for
 * all the loads of a request, so limits are not read again for each load.
 *
 * @param defaultLimits      limits of the DEFAULT profile, for customers without a profile
 * @param limitsByProfileId  limits of every profile, by profile id
 */
public record VelocityLimitProfiles(
		VelocityLimits defaultLimits,
		Map<Long, VelocityLimits> limitsByProfileId) {

	public VelocityLimitProfiles {

		limitsByProfileId = Map.copyOf(limitsByProfileId);
	}

	/**
	 * @param profileId the customer's profile id, or null for the DEFAULT profile
	 * @throws IllegalStateException if the profile is not in this snapshot
	 */
	public VelocityLimits limitsFor(Long profileId) {

		if (profileId == null) {
			return defaultLimits;
		}
		VelocityLimits limits = limitsByProfileId.get(profileId);
		if (limits == null) {
			throw new IllegalStateException("Unknown velocity limit profile: " + profileId);
		}
		return limits;
	}
}
