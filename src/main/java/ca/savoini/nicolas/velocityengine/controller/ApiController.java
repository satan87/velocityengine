package ca.savoini.nicolas.velocityengine.controller;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.parser.LoadRequestParser;
import ca.savoini.nicolas.velocityengine.service.LoadListService;
import ca.savoini.nicolas.velocityengine.service.LoadService;
import ca.savoini.nicolas.velocityengine.service.VelocityLimitProfileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * JSON entry points: a single load attempt, or a list of load attempts.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class ApiController {

	private final LoadRequestParser loadRequestParser;
	private final LoadService loadService;
	private final VelocityLimitProfileService velocityLimitProfileService;
	private final LoadListService loadListService;

	/**
	 * Decides one load attempt, sent in the same JSON format as a line of the import file.
	 * <p>
	 * The body is read as text and validated by {@link LoadRequestParser}, so the API and the file
	 * import accept exactly the same payloads. The limit profiles are loaded first, then the load is
	 * decided in its own transaction, as for the file import and the load list.
	 *
	 * @return 200 with the decision, or 204 with no body when the load is an ignored duplicate
	 */
	@PostMapping(path = "/load",
			consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<LoadResponse> load(@RequestBody String body) {

		LoadRequest loadRequest = loadRequestParser.parse(body);
		log.info("Load request received [loadId={}, customerId={}]",
				loadRequest.loadId(), loadRequest.customerId());
		return loadService.process(loadRequest, velocityLimitProfileService.loadAll())
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	/**
	 * Decides a list of load attempts, sent as a JSON array of the same objects as {@link #load(String)}.
	 * <p>
	 * As in the home task, loads must be in chronological order: a list out of order is rejected
	 * with 400 before any load is processed, and so is a list with an invalid item.
	 *
	 * @return 200 with one decision per load, in input order; ignored duplicates get no entry
	 */
	@PostMapping(path = "/loads",
			consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<List<LoadResponse>> loadList(@RequestBody String body) {

		List<LoadRequest> loadRequests = loadRequestParser.parseList(body);
		log.info("Load list received [loadCount={}]",
				loadRequests.size());
		return ResponseEntity.ok(loadListService.processList(loadRequests));
	}
}
