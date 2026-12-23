package ca.savoini.nicolas.velocityengine.controller;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import ca.savoini.nicolas.velocityengine.parser.LoadRequestParser;
import ca.savoini.nicolas.velocityengine.service.LoadService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiControllerTest {

	private static final String BODY = "{\"id\":\"15887\",\"customer_id\":\"528\",\"load_amount\":\"$3318.47\",\"time\":\"2000-01-01T00:00:00Z\"}";
	private static final LoadRequest LOAD_REQUEST = new LoadRequest(
			"15887", "528", new BigDecimal("3318.47"), Instant.parse("2000-01-01T00:00:00Z"));

	@Mock
	private LoadRequestParser loadRequestParser;

	@Mock
	private LoadService loadService;

	@InjectMocks
	private ApiController apiController;

	@Test
	void decidedLoadReturnsOkWithTheDecision() {

		when(loadRequestParser.parse(BODY)).thenReturn(LOAD_REQUEST);
		when(loadService.process(LOAD_REQUEST)).thenReturn(Optional.of(new LoadResponse("15887", "528", false)));

		ResponseEntity<LoadResponse> response = apiController.load(BODY);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isEqualTo(new LoadResponse("15887", "528", false));
	}

	@Test
	void ignoredDuplicateReturnsNoContent() {

		when(loadRequestParser.parse(BODY)).thenReturn(LOAD_REQUEST);
		when(loadService.process(LOAD_REQUEST)).thenReturn(Optional.empty());

		ResponseEntity<LoadResponse> response = apiController.load(BODY);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getBody()).isNull();
	}

	@Test
	void invalidBodyIsRejectedBeforeAnyProcessing() {

		when(loadRequestParser.parse("{}")).thenThrow(new InvalidLoadRequestException("Missing field: id"));

		assertThatThrownBy(() -> apiController.load("{}")).isInstanceOf(InvalidLoadRequestException.class);
		verifyNoInteractions(loadService);
	}
}
