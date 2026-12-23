package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Data-driven integration tests for the single-load API ({@code POST /api/load}).
 * <p>
 * Each scenario is a folder under {@code src/test/resources/integration-test-api/} containing:
 * <ul>
 *   <li>{@code SQL_Prepare_*.sql}: run before the HTTP call;</li>
 *   <li>{@code request.json}: the request body, sent as {@code application/json};</li>
 *   <li>{@code expected_output.txt} (optional): the expected response body;</li>
 *   <li>{@code SQL_Assert_*.properties}: a {@code query} returning one value, and the expected {@code result};</li>
 *   <li>{@code SQL_Cleaning_*.sql}: always run at the end, to put the database back as it was.</li>
 * </ul>
 * The folder name is sent as the {@code trace_id} header, so asserts and cleaning find the
 * scenario's {@code inbound_request_log} row with {@code trace_id = '<FOLDER>'} (36 characters at most).
 */
class ApiImportIntegrationTest extends AbstractIntegrationTest {

	private static final String LOAD_URL = "/api/load";
	private static final String SCENARIO_ROOT = "classpath:integration-test-api/";
	private static final String REQUEST_FILE = "request.json";

	@ParameterizedTest(name = "{0}")
	@MethodSource("scenarios")
	void apiScenario(String folder, int expectedHttpStatus) throws Exception {

		String scenarioPath = SCENARIO_ROOT + folder + "/";
		try {
			runScripts(scenarioPath + "SQL_Prepare_*.sql");
			Resource requestFile = resourceResolver.getResource(scenarioPath + REQUEST_FILE);
			MvcResult result = mockMvc.perform(post(LOAD_URL)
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

	/** Scenario folder (also the trace id), expected HTTP status. */
	static Stream<Arguments> scenarios() {

		return Stream.of(
				Arguments.of("API_LOAD_ACCEPTED", 200),
				Arguments.of("API_LOAD_DENIED_DAILY_AMOUNT", 200),
				Arguments.of("API_LOAD_DUPLICATE", 204),
				Arguments.of("API_LOAD_INVALID_AMOUNT", 400),
				Arguments.of("API_LOAD_MALFORMED_JSON", 400)
		);
	}
}
