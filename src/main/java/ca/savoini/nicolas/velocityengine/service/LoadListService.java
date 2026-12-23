package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides a list of load attempts received in one API call.
 * <p>
 * The list is checked first (size, chronological order); nothing is processed when it fails.
 * Then each load is decided by {@link LoadService} in its own transaction, in input order, with the
 * limit profiles loaded once for the whole list. If an unexpected error stops the list midway,
 * the loads already decided stay recorded.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoadListService {

	private final LoadService loadService;
	private final VelocityLimitProfileService velocityLimitProfileService;
	private final LoadListProperties loadListProperties;

	/**
	 * @return one decision per load, in input order; ignored duplicates get no entry
	 * @throws InvalidLoadRequestException when the list is too long or not in chronological order
	 */
	public List<LoadResponse> processList(List<LoadRequest> loadRequests) {

		requireWithinMaximum(loadRequests);
		requireChronologicalOrder(loadRequests);
		VelocityLimitProfiles velocityLimitProfiles = velocityLimitProfileService.loadAll();
		List<LoadResponse> loadResponses = new ArrayList<>(loadRequests.size());
		for (LoadRequest loadRequest : loadRequests) {
			loadService.process(loadRequest, velocityLimitProfiles).ifPresent(loadResponses::add);
		}
		log.info("Load list processed [loadCount={}, responseCount={}]",
				loadRequests.size(), loadResponses.size());
		return loadResponses;
	}

	private void requireWithinMaximum(List<LoadRequest> loadRequests) {

		if (loadRequests.size() > loadListProperties.maximumLoads()) {
			throw new InvalidLoadRequestException("Load list has " + loadRequests.size()
					+ " loads, the maximum is " + loadListProperties.maximumLoads());
		}
	}

	/** Each load must not be earlier than the one before it (equal times are accepted). */
	private static void requireChronologicalOrder(List<LoadRequest> loadRequests) {

		for (int index = 1; index < loadRequests.size(); index++) {
			LoadRequest previous = loadRequests.get(index - 1);
			LoadRequest current = loadRequests.get(index);
			if (current.loadTime().isBefore(previous.loadTime())) {
				throw new InvalidLoadRequestException("Loads must be in chronological order: loads[" + index + "] ("
						+ current.loadTime() + ") is earlier than loads[" + (index - 1) + "] (" + previous.loadTime() + ")");
			}
		}
	}
}
