package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Data-driven integration tests for the file import endpoint.
 * <p>
 * Each scenario is a folder under {@code src/test/resources/integration-test/} containing:
 * <ul>
 *   <li>{@code SQL_Prepare_*.sql}: run before the HTTP call;</li>
 *   <li>the input file to upload;</li>
 *   <li>{@code expected_output.txt} (optional): the expected response body, compared line by line;</li>
 *   <li>{@code SQL_Assert_*.properties}: a {@code query} returning one value, and the expected {@code result};</li>
 *   <li>{@code SQL_Cleaning_*.sql}: always run at the end, to put the database back as it was.</li>
 * </ul>
 * The folder name is sent as the {@code trace_id} header, so asserts and cleaning find the
 * scenario's {@code inbound_request_log} row with {@code trace_id = '<FOLDER>'} (36 characters at most).
 * Files of the same kind run in file name order ({@code _01}, {@code _02}, ...). The shared scenario
 * code lives in {@link AbstractIntegrationTest}.
 */
class FileImportIntegrationTest extends AbstractIntegrationTest {

	private static final String FILE_IMPORT_URL = "/api/file/file-import";
	private static final String SCENARIO_ROOT = "classpath:integration-test/";

	@ParameterizedTest(name = "{0}")
	@MethodSource("scenarios")
	void fileImportScenario(String folder, String inputFileName, int expectedHttpStatus) throws Exception {

		String scenarioPath = SCENARIO_ROOT + folder + "/";
		try {
			runScripts(scenarioPath + "SQL_Prepare_*.sql");
			Resource inputFile = resourceResolver.getResource(scenarioPath + inputFileName);
			MockMultipartFile file = new MockMultipartFile("file", inputFileName,
					MediaType.TEXT_PLAIN_VALUE, inputFile.getContentAsByteArray());
			MvcResult result = mockMvc.perform(multipart(FILE_IMPORT_URL).file(file)
							.header(TraceContext.TRACE_ID_HEADER, folder))
					.andExpect(status().is(expectedHttpStatus))
					.andReturn();
			assertExpectedOutput(scenarioPath + EXPECTED_OUTPUT_FILE, result.getResponse().getContentAsString(StandardCharsets.UTF_8));
			runAsserts(scenarioPath + "SQL_Assert_*.properties");
		} finally {
			runScripts(scenarioPath + "SQL_Cleaning_*.sql");
		}
	}

	/** Scenario folder, input file to upload, expected HTTP status. */
	static Stream<Arguments> scenarios() {

		return Stream.of(
				Arguments.of("LOAD_EMPTY_FILE", "input_empty_file.txt", 200),
				Arguments.of("LOAD_ONE_VALID_LOAD", "input_one_valid_load.txt", 200),
				Arguments.of("LOAD_DUPLICATE_ID_SAME_CUSTOMER", "input_duplicate_id_same_customer.txt", 200),
				Arguments.of("LOAD_DAILY_COUNT_EXCEEDED", "input_daily_count_exceeded.txt", 200),
				Arguments.of("LOAD_CUSTOM_PROFILE_DAILY_COUNT", "input_custom_profile_daily_count.txt", 200),
				Arguments.of("LOAD_DAILY_AMOUNT_EXCEEDED", "input_daily_amount_exceeded.txt", 200),
				Arguments.of("LOAD_DAILY_AMOUNT_EXCEEDED_2", "input_daily_amount_exceeded_2.txt", 200),
				Arguments.of("LOAD_DAILY_AMOUNT_EXCEEDED_3", "input_daily_amount_exceeded_3.txt", 200),
				Arguments.of("LOAD_WEEKLY_AMOUNT_EXCEEDED", "input_weekly_amount_exceeded.txt", 200),
				Arguments.of("LOAD_WEEKLY_AMOUNT_ACROSS_YEAR", "input_weekly_amount_across_year.txt", 200),
				Arguments.of("LOAD_HOME_TASK_FULL_FILE", "input_home_task_full_file.txt", 200)
		);
	}
}
