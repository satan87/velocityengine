package ca.savoini.nicolas.velocityengine.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeyFilterTest {

	private static final String API_KEY = "test-key";

	private ApiKeyFilter apiKeyFilter;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;
	private boolean chainCalled;

	@BeforeEach
	void setUp() {

		apiKeyFilter = new ApiKeyFilter(new ApiKeyProperties(API_KEY, List.of("/api/")));
		request = new MockHttpServletRequest("POST", "/api/load");
		response = new MockHttpServletResponse();
		chainCalled = false;
	}

	@Test
	void validKeyLetsTheRequestThrough() throws Exception {

		request.addHeader(ApiKeyFilter.API_KEY_HEADER, API_KEY);

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertThat(chainCalled).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void missingKeyIsRejectedWithUnauthorizedAndNoBody() throws Exception {

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertRejected();
	}

	@Test
	void wrongKeyIsRejectedWithUnauthorizedAndNoBody() throws Exception {

		request.addHeader(ApiKeyFilter.API_KEY_HEADER, "wrong-key");

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertRejected();
	}

	@Test
	void keyThatOnlyStartsWithTheValidKeyIsRejected() throws Exception {

		request.addHeader(ApiKeyFilter.API_KEY_HEADER, API_KEY + "-extra");

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertRejected();
	}

	@Test
	void blankKeyIsRejected() throws Exception {

		request.addHeader(ApiKeyFilter.API_KEY_HEADER, "");

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertRejected();
	}

	@Test
	void fileImportRequiresTheKeyToo() throws Exception {

		request.setRequestURI("/api/file/file-import");

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertRejected();
	}

	@Test
	void pathOutsideTheProtectedPrefixesIsNotChecked() throws Exception {

		request.setRequestURI("/actuator/health");

		apiKeyFilter.doFilter(request, response, recordingChain());

		assertThat(chainCalled).isTrue();
	}

	private void assertRejected() throws Exception {

		assertThat(chainCalled).isFalse();
		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentAsString()).isEmpty();
	}

	private FilterChain recordingChain() {

		return (chainRequest, chainResponse) -> chainCalled = true;
	}
}
