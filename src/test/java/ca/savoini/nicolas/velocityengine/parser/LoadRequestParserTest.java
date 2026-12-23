package ca.savoini.nicolas.velocityengine.parser;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoadRequestParserTest {

	private final LoadRequestParser loadRequestParser = new LoadRequestParser(JsonMapper.builder().build());

	@Test
	void validLineIsParsed() {

		LoadRequest loadRequest = loadRequestParser.parse(
				"{\"id\":\"15887\",\"customer_id\":\"528\",\"load_amount\":\"$3318.47\",\"time\":\"2000-01-01T00:00:00Z\"}");

		assertThat(loadRequest.loadId()).isEqualTo("15887");
		assertThat(loadRequest.customerId()).isEqualTo("528");
		assertThat(loadRequest.loadAmount()).isEqualByComparingTo(new BigDecimal("3318.47"));
		assertThat(loadRequest.loadTime()).isEqualTo(Instant.parse("2000-01-01T00:00:00Z"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"$5000", "$5000.0", "$0.01", "3318.47"})
	void amountWithZeroToTwoDecimalsIsAccepted(String amount) {

		LoadRequest loadRequest = loadRequestParser.parse(line("15887", "528", amount, "2000-01-01T00:00:00Z"));

		assertThat(loadRequest.loadAmount()).isPositive();
	}

	@ParameterizedTest
	@ValueSource(strings = {"$3318.476", "$-10.00", "$abc", "$1,000.00", "€10.00"})
	void malformedAmountIsRejected(String amount) {

		assertThatThrownBy(() -> loadRequestParser.parse(line("15887", "528", amount, "2000-01-01T00:00:00Z")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageContaining("load_amount");
	}

	@Test
	void zeroAmountIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse(line("15887", "528", "$0.00", "2000-01-01T00:00:00Z")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageContaining("positive");
	}

	@Test
	void invalidTimeIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse(line("15887", "528", "$10.00", "2000-01-01 00:00:00")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageContaining("time");
	}

	@Test
	void missingIdIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse(
				"{\"customer_id\":\"528\",\"load_amount\":\"$10.00\",\"time\":\"2000-01-01T00:00:00Z\"}"))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Missing field: id");
	}

	@Test
	void blankCustomerIdIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse(line("15887", "  ", "$10.00", "2000-01-01T00:00:00Z")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Missing field: customer_id");
	}

	@Test
	void tooLongIdentifierIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse(line("1".repeat(51), "528", "$10.00", "2000-01-01T00:00:00Z")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageContaining("id is longer than 50");
	}

	@Test
	void malformedJsonIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parse("{\"id\":\"15887\","))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Load request is not valid JSON");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   "})
	void emptyInputIsRejected(String json) {

		assertThatThrownBy(() -> loadRequestParser.parse(json))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Load request is empty");
	}

	private static String line(String id, String customerId, String loadAmount, String time) {

		return "{\"id\":\"" + id + "\",\"customer_id\":\"" + customerId
				+ "\",\"load_amount\":\"" + loadAmount + "\",\"time\":\"" + time + "\"}";
	}

	@Test
	void listIsParsedInInputOrder() {

		List<LoadRequest> loadRequests = loadRequestParser.parseList("["
				+ line("1", "528", "$10.00", "2000-01-01T00:00:00Z") + ","
				+ line("2", "273", "$20.00", "2000-01-01T01:00:00Z") + "]");

		assertThat(loadRequests).extracting(LoadRequest::loadId).containsExactly("1", "2");
		assertThat(loadRequests.get(1).loadAmount()).isEqualByComparingTo("20.00");
	}

	@Test
	void emptyListIsParsed() {

		assertThat(loadRequestParser.parseList("[]")).isEmpty();
	}

	@Test
	void listThatIsNotAnArrayIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parseList(line("1", "528", "$10.00", "2000-01-01T00:00:00Z")))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Load list must be a JSON array");
	}

	@Test
	void malformedListIsRejected() {

		assertThatThrownBy(() -> loadRequestParser.parseList("[{\"id\":"))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Load list is not valid JSON");
	}

	@Test
	void invalidItemIsRejectedWithItsPosition() {

		assertThatThrownBy(() -> loadRequestParser.parseList("["
				+ line("1", "528", "$10.00", "2000-01-01T00:00:00Z") + ","
				+ line("2", "528", "$-5.00", "2000-01-01T01:00:00Z") + "]"))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageStartingWith("loads[1]: load_amount must be positive");
	}

	@Test
	void itemThatIsNotAnObjectIsRejectedWithItsPosition() {

		assertThatThrownBy(() -> loadRequestParser.parseList("[\"15887\"]"))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("loads[0]: must be a JSON object");
	}
}
