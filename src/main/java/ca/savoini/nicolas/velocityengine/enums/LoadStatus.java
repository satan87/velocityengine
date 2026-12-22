package ca.savoini.nicolas.velocityengine.enums;

/** Outcome of a load attempt. */
public enum LoadStatus {
	/** The load was within all velocity limits. */
	ACCEPTED,
	/** A velocity limit was exceeded; see {@link DenialReason}. */
	DENIED,
	/** Duplicate load id for this customer: no response is returned. */
	IGNORED
}
