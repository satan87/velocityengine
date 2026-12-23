package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.VelocityengineApplication;
import ca.savoini.nicolas.velocityengine.requestlog.InboundRequestLogFilter;
import ca.savoini.nicolas.velocityengine.security.ApiKeyFilter;
import ca.savoini.nicolas.velocityengine.security.ApiKeyProperties;
import ca.savoini.nicolas.velocityengine.tracing.TracingFilter;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Base class for all integration tests.
 * <p>
 * Starts the full Spring context with the {@code integration-test} profile,
 * which points the datasource at a Testcontainers PostgreSQL instance.
 * <p>
 * The application class is referenced explicitly because this package sits
 * outside {@code ca.savoini.nicolas.velocityengine}, so Spring cannot find it
 * by scanning up the package tree.
 * <p>
 * Also holds what data-driven scenarios share: a {@link MockMvc} going through the same filters as
 * the application (tracing, request log, API key) and sending the valid API key on every request,
 * and the scenario files ({@code SQL_Prepare_*.sql},
 * {@code expected_output.txt}, {@code SQL_Assert_*.properties}, {@code SQL_Cleaning_*.sql}).
 * Files of the same kind run in file name order ({@code _01}, {@code _02}, ...).
 */
@Slf4j
@SpringBootTest(classes = VelocityengineApplication.class)
@ActiveProfiles("integration-test")
public abstract class AbstractIntegrationTest {

	protected static final String EXPECTED_OUTPUT_FILE = "expected_output.txt";

	protected final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

	@Autowired
	private WebApplicationContext webApplicationContext;

	@Autowired
	private TracingFilter tracingFilter;

	@Autowired
	private InboundRequestLogFilter inboundRequestLogFilter;

	@Autowired
	private ApiKeyFilter apiKeyFilter;

	@Autowired
	private ApiKeyProperties apiKeyProperties;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	protected MockMvc mockMvc;

	/** Same filters as {@link #mockMvc}, but sends no API key: for API key checks. */
	protected MockMvc mockMvcWithoutApiKey;

	@BeforeEach
	void setUpMockMvc() {

		mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.addFilters(tracingFilter, inboundRequestLogFilter, apiKeyFilter)
				.defaultRequest(get("/").header(ApiKeyFilter.API_KEY_HEADER, apiKeyProperties.value()))
				.build();
		mockMvcWithoutApiKey = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.addFilters(tracingFilter, inboundRequestLogFilter, apiKeyFilter)
				.build();
	}

	/** Runs every SQL script matching the pattern, in file name order. */
	protected void runScripts(String pattern) throws IOException {

		for (Resource script : sortedResources(pattern)) {
			new ResourceDatabasePopulator(script).execute(dataSource);
		}
	}

	/**
	 * Compares the response body with the expected output file, line by line, when the
	 * scenario has one. Trailing empty lines are ignored on both sides.
	 */
	protected void assertExpectedOutput(String location, String responseBody) throws IOException {

		Resource expectedOutputFile = resourceResolver.getResource(location);
		if (!expectedOutputFile.exists()) {
			return;
		}
		List<String> expectedLines = nonEmptyLines(expectedOutputFile.getContentAsString(StandardCharsets.UTF_8));
		List<String> actualLines = nonEmptyLines(responseBody);
		log.info("Expected output check [file={}, expectedLines={}, actualLines={}]", expectedOutputFile.getFilename(), expectedLines.size(), actualLines.size());
		assertThat(actualLines).as(expectedOutputFile.getFilename()).containsExactlyElementsOf(expectedLines);
	}

	/** Runs every SQL assert matching the pattern: {@code query} must return {@code result}. */
	protected void runAsserts(String pattern) throws IOException {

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

	private static List<String> nonEmptyLines(String content) {

		return content.lines()
				.map(String::strip)
				.filter(line -> !line.isEmpty())
				.toList();
	}

	private List<Resource> sortedResources(String pattern) throws IOException {

		return Arrays.stream(resourceResolver.getResources(pattern))
				.sorted(Comparator.comparing(Resource::getFilename))
				.toList();
	}
}
