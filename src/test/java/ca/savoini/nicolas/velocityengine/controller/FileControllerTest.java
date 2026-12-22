package ca.savoini.nicolas.velocityengine.controller;

import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.service.FileImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileControllerTest {

	private static final MockMultipartFile FILE = new MockMultipartFile("file", "input.txt", "text/plain", new byte[0]);

	@Mock
	private FileImportService fileImportService;

	private FileController fileController;

	@BeforeEach
	void setUp() {

		fileController = new FileController(fileImportService, JsonMapper.builder().build());
	}

	@Test
	void noResponseGivesAnEmptyBody() {

		when(fileImportService.importFile(FILE)).thenReturn(List.of());

		ResponseEntity<String> response = fileController.importFile(FILE);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void responsesAreWrittenAsOneJsonLinePerLoadInOrder() {

		when(fileImportService.importFile(FILE)).thenReturn(List.of(
				new LoadResponse("15887", "528", true),
				new LoadResponse("7528", "273", false)));

		ResponseEntity<String> response = fileController.importFile(FILE);

		assertThat(response.getBody()).isEqualTo(
				"{\"id\":\"15887\",\"customer_id\":\"528\",\"accepted\":true}\n"
						+ "{\"id\":\"7528\",\"customer_id\":\"273\",\"accepted\":false}\n");
	}
}
