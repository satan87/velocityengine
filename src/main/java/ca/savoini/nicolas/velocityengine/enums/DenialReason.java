package ca.savoini.nicolas.velocityengine.enums;

/** Velocity limit that caused a load to be denied. */
public enum DenialReason {
	/** More than $5,000 loaded in one day (UTC). */
	DAILY_AMOUNT,
	/** More than 3 loads in one day (UTC). */
	DAILY_COUNT,
	/** More than $20,000 loaded in one week (Monday to Sunday, UTC). */
	WEEKLY_AMOUNT
}
