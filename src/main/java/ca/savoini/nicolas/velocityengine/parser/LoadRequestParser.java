package ca.savoini.nicolas.velocityengine.parser;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * Parses and validates one JSON load attempt, e.g.
 * {@code {"id":"15887","customer_id":"528","load_amount":"$3318.47","time":"2000-01-01T00:00:00Z"}}.
 */
@Component
@RequiredArgsConstructor
public class LoadRequestParser {

	private static final int MAXIMUM_IDENTIFIER_LENGTH = 50;

	private final JsonMapper jsonMapper;

	public LoadRequest parse(String json) {

		LoadPayload payload = readPayload(json);
		return new LoadRequest(
				requireIdentifier("id", payload.id()),
				requireIdentifier("customer_id", payload.customerId()),
				parseLoadAmount(payload.loadAmount()),
				parseLoadTime(payload.time()));
	}

	private LoadPayload readPayload(String json) {

		if (json == null || json.isBlank()) {
			throw new InvalidLoadRequestException("Load request is empty");
		}
		try {
			return jsonMapper.readValue(json, LoadPayload.class);
		} catch (JacksonException exception) {
			throw new InvalidLoadRequestException("Load request is not valid JSON", exception);
		}
	}

	private String requireIdentifier(String fieldName, String value) {

		if (value == null || value.isBlank()) {
			throw new InvalidLoadRequestException("Missing field: " + fieldName);
		}
		if (value.length() > MAXIMUM_IDENTIFIER_LENGTH) {
			throw new InvalidLoadRequestException(fieldName + " is longer than " + MAXIMUM_IDENTIFIER_LENGTH + " characters");
		}
		return value;
	}

	private BigDecimal parseLoadAmount(String value) {

		if (value == null || value.isBlank()) {
			throw new InvalidLoadRequestException("Missing field: load_amount");
		}
		BigDecimal loadAmount;
		try {
			loadAmount = new BigDecimal(value.replace("$", ""));
		} catch (NumberFormatException exception) {
			throw new InvalidLoadRequestException("load_amount must look like $123.45: " + value, exception);
		}
		if (loadAmount.signum() <= 0) {
			throw new InvalidLoadRequestException("load_amount must be positive: " + value);
		}
		if (loadAmount.scale() > 2) {
			throw new InvalidLoadRequestException("load_amount must have at most 2 decimals: " + value);
		}
		return loadAmount;
	}

	private Instant parseLoadTime(String value) {

		if (value == null || value.isBlank()) {
			throw new InvalidLoadRequestException("Missing field: time");
		}
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException exception) {
			throw new InvalidLoadRequestException("time must be an ISO-8601 UTC timestamp: " + value, exception);
		}
	}

	/** Raw JSON shape: every field is read as text, then validated above. */
	private record LoadPayload(
			@JsonProperty("id") String id,
			@JsonProperty("customer_id") String customerId,
			@JsonProperty("load_amount") String loadAmount,
			@JsonProperty("time") String time) {
	}
}
