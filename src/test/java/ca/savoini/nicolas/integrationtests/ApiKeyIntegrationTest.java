package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.requestlog.InboundRequestLogFilter;
import ca.savoini.nicolas.velocityengine.security.ApiKeyFilter;
import ca.savoini.nicolas.velocityengine.security.ApiKeyProperties;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import ca.savoini.nicolas.velocityengine.tracing.TracingFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API key checks through the full filter chain (tracing, request log, API key), with a
 * {@link MockMvc} that sends no key by default, unlike the scenario tests.
 * Each test uses its own trace id to find its {@code inbound_request_log} row.
 */
class ApiKeyIntegrationTest extends AbstractIntegrationTest {

	private static final String TRACE_ID_PREFIX = "API_KEY_";
	private static final String VALID_LOAD = "{\"id\":\"9001\",\"customer_id\":\"990\",\"load_amount\":\"$1.00\",\"time\":\"2000-01-03T12:00:00Z\"}";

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
	private JdbcTemplate jdbcTemplate;

	private MockMvc mockMvcWithoutKey;

	@BeforeEach
	void setUp() {

		mockMvcWithoutKey = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.addFilters(tracingFilter, inboundRequestLogFilter, apiKeyFilter)
				.build();
	}

	@AfterEach
	void cleanUp() {

		jdbcTemplate.update("DELETE FROM fund_load WHERE customer_id IN (SELECT id FROM customer WHERE customer_id = '990')");
		jdbcTemplate.update("DELETE FROM customer WHERE customer_id = '990'");
		jdbcTemplate.update("DELETE FROM inbound_request_log WHERE trace_id LIKE '" + TRACE_ID_PREFIX + "%'");
	}

	@Test
	void callWithoutKeyIsRejectedWithUnauthorizedAndNoBody() throws Exception {

		mockMvcWithoutKey.perform(post("/api/load")
						.header(TraceContext.TRACE_ID_HEADER, TRACE_ID_PREFIX + "MISSING")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_LOAD))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string(""));

		assertThat(customerCount()).isZero();
		assertThat(loggedStatus(TRACE_ID_PREFIX + "MISSING")).isEqualTo(401);
	}

	@Test
	void callWithWrongKeyIsRejectedAndTheKeyIsMaskedInTheLog() throws Exception {

		mockMvcWithoutKey.perform(post("/api/load")
						.header(TraceContext.TRACE_ID_HEADER, TRACE_ID_PREFIX + "WRONG")
						.header(ApiKeyFilter.API_KEY_HEADER, "wrong-key-value")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_LOAD))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string(""));

		assertThat(customerCount()).isZero();
		assertThat(loggedStatus(TRACE_ID_PREFIX + "WRONG")).isEqualTo(401);
		assertThat(loggedHeaders(TRACE_ID_PREFIX + "WRONG")).doesNotContain("wrong-key-value").contains("***");
	}

	@Test
	void callWithValidKeyIsProcessed() throws Exception {

		mockMvcWithoutKey.perform(post("/api/load")
						.header(TraceContext.TRACE_ID_HEADER, TRACE_ID_PREFIX + "VALID")
						.header(ApiKeyFilter.API_KEY_HEADER, apiKeyProperties.value())
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_LOAD))
				.andExpect(status().isOk());

		assertThat(customerCount()).isEqualTo(1);
		assertThat(loggedHeaders(TRACE_ID_PREFIX + "VALID")).doesNotContain(apiKeyProperties.value());
	}

	@Test
	void fileImportWithoutKeyIsRejected() throws Exception {

		MockMultipartFile file = new MockMultipartFile("file", "input.txt", MediaType.TEXT_PLAIN_VALUE, VALID_LOAD.getBytes());

		mockMvcWithoutKey.perform(multipart("/api/file/file-import").file(file))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string(""));

		assertThat(customerCount()).isZero();
	}

	private Integer customerCount() {

		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM customer WHERE customer_id = '990'", Integer.class);
	}

	private Integer loggedStatus(String traceId) {

		return jdbcTemplate.queryForObject("SELECT response_status FROM inbound_request_log WHERE trace_id = ?", Integer.class, traceId);
	}

	private String loggedHeaders(String traceId) {

		return jdbcTemplate.queryForObject("SELECT request_headers FROM inbound_request_log WHERE trace_id = ?", String.class, traceId);
	}
}
