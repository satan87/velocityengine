package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Data-driven integration tests for the JSON API: single load ({@code POST /api/load}) and
 * load list ({@code POST /api/loads}).
 * <p>
 * Each scenario is a folder under {@code src/test/resources/integration-test-api/} containing:
 * <ul>
 *   <li>{@code SQL_Prepare_*.sql}: run before the HTTP call;</li>
 *   <li>{@code request.json}: the request body, sent as {@code application/json};</li>
 *   <li>{@code no_api_key} (optional, empty marker file): send the request without the API key;</li>
 *   <li>{@code expected_output.txt} (optional): the expected response body;</li>
 *   <li>{@code SQL_Assert_*.properties}: a {@code query} returning one value, and the expected {@code result};</li>
 *   <li>{@code SQL_Cleaning_*.sql}: always run at the end, to put the database back as it was.</li>
 * </ul>
 * The folder name is sent as the {@code trace_id} header, so asserts and cleaning find the
 * scenario's {@code inbound_request_log} row with {@code trace_id = '<FOLDER>'} (36 characters at most).
 */
class ApiImportIntegrationTest extends AbstractIntegrationTest {

	private static final String LOAD_URL = "/api/load";
	private static final String LOAD_LIST_URL = "/api/loads";
	private static final String SCENARIO_ROOT = "classpath:integration-test-api/";
	private static final String REQUEST_FILE = "request.json";
	private static final String NO_API_KEY_MARKER = "no_api_key";

	@ParameterizedTest(name = "{0}")
	@MethodSource("scenarios")
	void apiScenario(String folder, String url, int expectedHttpStatus) throws Exception {

		String scenarioPath = SCENARIO_ROOT + folder + "/";
		try {
			runScripts(scenarioPath + "SQL_Prepare_*.sql");
			Resource requestFile = resourceResolver.getResource(scenarioPath + REQUEST_FILE);
			MockMvc client = resourceResolver.getResource(scenarioPath + NO_API_KEY_MARKER).exists() ? mockMvcWithoutApiKey : mockMvc;
			MvcResult result = client.perform(post(url)
							.header(TraceContext.TRACE_ID_HEADER, folder)
							.contentType(MediaType.APPLICATION_JSON)
							.content(requestFile.getContentAsByteArray()))
					.andExpect(status().is(expectedHttpStatus))
					.andReturn();
			assertExpectedOutput(scenarioPath + EXPECTED_OUTPUT_FILE, result.getResponse().getContentAsString(StandardCharsets.UTF_8));
			runAsserts(scenarioPath + "SQL_Assert_*.properties");
		} finally {
			runScripts(scenarioPath + "SQL_Cleaning_*.sql");
		}
	}

	/** Scenario folder (also the trace id), URL to call, expected HTTP status. */
	static Stream<Arguments> scenarios() {

		return Stream.of(
				Arguments.of("API_LOAD_ACCEPTED", LOAD_URL, 200),
				Arguments.of("API_LOAD_DENIED_DAILY_AMOUNT", LOAD_URL, 200),
				Arguments.of("API_LOAD_DUPLICATE", LOAD_URL, 204),
				Arguments.of("API_LOAD_INVALID_AMOUNT", LOAD_URL, 400),
				Arguments.of("API_LOAD_MALFORMED_JSON", LOAD_URL, 400),
				Arguments.of("API_LOAD_NO_API_KEY", LOAD_URL, 401),
				Arguments.of("API_LOADS_PROCESSED", LOAD_LIST_URL, 200),
				Arguments.of("API_LOADS_EMPTY", LOAD_LIST_URL, 200),
				Arguments.of("API_LOADS_NOT_CHRONOLOGICAL", LOAD_LIST_URL, 400),
				Arguments.of("API_LOADS_INVALID_ITEM", LOAD_LIST_URL, 400),
				Arguments.of("API_LOADS_NOT_AN_ARRAY", LOAD_LIST_URL, 400)
		);
	}
}
