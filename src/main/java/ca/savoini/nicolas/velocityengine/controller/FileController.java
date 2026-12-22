package ca.savoini.nicolas.velocityengine.controller;

import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.service.FileImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * File-based entry point: processes a file of load attempts, one JSON payload per line.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/file")
public class FileController {

	private final FileImportService fileImportService;
	private final JsonMapper jsonMapper;

	/**
	 * Imports a file of load attempts and returns one JSON response per processed line
	 * (newline-delimited JSON), in input order. Ignored duplicates and invalid lines produce no line.
	 */
	@PostMapping(path = "/file-import",
			consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
			produces = MediaType.APPLICATION_NDJSON_VALUE)
	public ResponseEntity<String> importFile(@RequestParam("file") MultipartFile file) {

		log.info("File import received [fileName={}, sizeBytes={}]",
				file.getOriginalFilename(), file.getSize());
		List<LoadResponse> loadResponses = fileImportService.importFile(file);
		return ResponseEntity.ok(toNdjson(loadResponses));
	}

	private String toNdjson(List<LoadResponse> loadResponses) {

		StringBuilder ndjson = new StringBuilder();
		for (LoadResponse loadResponse : loadResponses) {
			ndjson.append(jsonMapper.writeValueAsString(loadResponse)).append('\n');
		}
		return ndjson.toString();
	}
}
