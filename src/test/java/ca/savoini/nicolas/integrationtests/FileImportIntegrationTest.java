package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.tracing.TracingFilter;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Files of the same kind run in file name order ({@code _01}, {@code _02}, ...).
 */
@Slf4j
class FileImportIntegrationTest extends AbstractIntegrationTest {

	private static final String FILE_IMPORT_URL = "/api/file/file-import";
	private static final String SCENARIO_ROOT = "classpath:integration-test/";
	private static final String EXPECTED_OUTPUT_FILE = "expected_output.txt";

	private final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

	@Autowired
	private WebApplicationContext webApplicationContext;

	@Autowired
	private TracingFilter tracingFilter;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {

		mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.addFilters(tracingFilter)
				.build();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("scenarios")
	void fileImportScenario(String folder, String inputFileName, int expectedHttpStatus) throws Exception {

		String scenarioPath = SCENARIO_ROOT + folder + "/";
		try {
			runScripts(scenarioPath + "SQL_Prepare_*.sql");
			Resource inputFile = resourceResolver.getResource(scenarioPath + inputFileName);
			MockMultipartFile file = new MockMultipartFile("file", inputFileName,
					MediaType.TEXT_PLAIN_VALUE, inputFile.getContentAsByteArray());
			MvcResult result = mockMvc.perform(multipart(FILE_IMPORT_URL).file(file))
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

	private void runScripts(String pattern) throws IOException {

		for (Resource script : sortedResources(pattern)) {
			new ResourceDatabasePopulator(script).execute(dataSource);
		}
	}

	/**
	 * Compares the response body with {@code expected_output.txt}, line by line, when the
	 * scenario has one. Trailing empty lines are ignored on both sides.
	 */
	private void assertExpectedOutput(String location, String responseBody) throws IOException {

		Resource expectedOutputFile = resourceResolver.getResource(location);
		if (!expectedOutputFile.exists()) {
			return;
		}
		List<String> expectedLines = nonEmptyLines(expectedOutputFile.getContentAsString(StandardCharsets.UTF_8));
		List<String> actualLines = nonEmptyLines(responseBody);
		log.info("Expected output check [file={}, expectedLines={}, actualLines={}]", expectedOutputFile.getFilename(), expectedLines.size(), actualLines.size());
		assertThat(actualLines).as(expectedOutputFile.getFilename()).containsExactlyElementsOf(expectedLines);
	}

	private static List<String> nonEmptyLines(String content) {

		return content.lines()
				.map(String::strip)
				.filter(line -> !line.isEmpty())
				.toList();
	}

	private void runAsserts(String pattern) throws IOException {

		for (Resource assertFile : sortedResources(pattern)) {
			Properties properties = PropertiesLoaderUtils.loadProperties(assertFile);
			String query = properties.getProperty("query");
			String expectedResult = properties.getProperty("result");
			assertThat(query).as("'query' in %s", assertFile.getFilename()).isNotBlank();
			assertThat(expectedResult).as("'result' in %s", assertFile.getFilename()).isNotNull();
			String actualResult = jdbcTemplate.queryForObject(query, String.class);
			log.info("SQL assert [file={}, query={}, result={}, expectedResult={}]", assertFile.getFilename(), query, actualResult, expectedResult);
			assertThat(actualResult).as(assertFile.getFilename()).isEqualTo(expectedResult);
		}
	}

	private List<Resource> sortedResources(String pattern) throws IOException {

		return Arrays.stream(resourceResolver.getResources(pattern))
				.sorted(Comparator.comparing(Resource::getFilename))
				.toList();
	}
}
