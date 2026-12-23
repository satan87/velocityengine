package ca.savoini.nicolas.velocityengine.parser;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses and validates JSON load attempts (one, or a list), e.g.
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

	/**
	 * Parses a JSON array of load attempts, each in the same format as {@link #parse(String)}.
	 * The whole list is validated before anything is returned: an invalid item names its position,
	 * e.g. {@code loads[2]: Missing field: id}.
	 */
	public List<LoadRequest> parseList(String json) {

		JsonNode loads = readTree(json);
		if (!loads.isArray()) {
			throw new InvalidLoadRequestException("Load list must be a JSON array");
		}
		List<LoadRequest> loadRequests = new ArrayList<>(loads.size());
		for (int index = 0; index < loads.size(); index++) {
			loadRequests.add(parseListItem(loads.get(index), index));
		}
		return loadRequests;
	}

	private JsonNode readTree(String json) {

		if (json == null || json.isBlank()) {
			throw new InvalidLoadRequestException("Load list is empty");
		}
		try {
			return jsonMapper.readTree(json);
		} catch (JacksonException exception) {
			throw new InvalidLoadRequestException("Load list is not valid JSON", exception);
		}
	}

	private LoadRequest parseListItem(JsonNode load, int index) {

		if (!load.isObject()) {
			throw new InvalidLoadRequestException("loads[" + index + "]: must be a JSON object");
		}
		try {
			return parse(load.toString());
		} catch (InvalidLoadRequestException exception) {
			throw new InvalidLoadRequestException("loads[" + index + "]: " + exception.getMessage(), exception);
		}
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

	private static String requireIdentifier(String fieldName, String value) {

		requireText(fieldName, value);
		if (value.length() > MAXIMUM_IDENTIFIER_LENGTH) {
			throw new InvalidLoadRequestException(fieldName + " is longer than " + MAXIMUM_IDENTIFIER_LENGTH + " characters");
		}
		return value;
	}

	private static BigDecimal parseLoadAmount(String value) {

		BigDecimal loadAmount = toBigDecimal(requireText("load_amount", value));
		requirePositiveWithAtMostTwoDecimals(loadAmount, value);
		return loadAmount;
	}

	private static Instant parseLoadTime(String value) {

		requireText("time", value);
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException exception) {
			throw new InvalidLoadRequestException("time must be an ISO-8601 UTC timestamp: " + value, exception);
		}
	}

	/** Shared by every field: missing or blank gives "Missing field: <name>". */
	private static String requireText(String fieldName, String value) {

		if (value == null || value.isBlank()) {
			throw new InvalidLoadRequestException("Missing field: " + fieldName);
		}
		return value;
	}

	/** Amount text without the dollar sign, e.g. {@code $3318.47} gives 3318.47. */
	private static BigDecimal toBigDecimal(String value) {

		try {
			return new BigDecimal(value.replace("$", ""));
		} catch (NumberFormatException exception) {
			throw new InvalidLoadRequestException("load_amount must look like $123.45: " + value, exception);
		}
	}

	private static void requirePositiveWithAtMostTwoDecimals(BigDecimal loadAmount, String value) {

		if (loadAmount.signum() <= 0) {
			throw new InvalidLoadRequestException("load_amount must be positive: " + value);
		}
		if (loadAmount.scale() > 2) {
			throw new InvalidLoadRequestException("load_amount must have at most 2 decimals: " + value);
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
