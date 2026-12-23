package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoadListServiceTest {

	private static final VelocityLimits LIMITS = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3);
	private static final VelocityLimitProfiles PROFILES = new VelocityLimitProfiles(LIMITS, Map.of(1L, LIMITS));
	private static final LoadRequest FIRST = loadAt("1", "2000-01-01T00:00:00Z");
	private static final LoadRequest SECOND = loadAt("2", "2000-01-01T01:00:00Z");
	private static final LoadRequest THIRD = loadAt("3", "2000-01-01T02:00:00Z");

	@Mock
	private LoadService loadService;

	@Mock
	private VelocityLimitProfileService velocityLimitProfileService;

	private LoadListService loadListService;

	@BeforeEach
	void setUp() {

		loadListService = new LoadListService(loadService, velocityLimitProfileService, new LoadListProperties(3));
	}

	@Test
	void loadsAreDecidedInInputOrderWithOneResponseEach() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
		when(loadService.process(FIRST, PROFILES)).thenReturn(Optional.of(new LoadResponse("1", "528", true)));
		when(loadService.process(SECOND, PROFILES)).thenReturn(Optional.of(new LoadResponse("2", "528", false)));

		List<LoadResponse> loadResponses = loadListService.processList(List.of(FIRST, SECOND));

		assertThat(loadResponses).containsExactly(new LoadResponse("1", "528", true), new LoadResponse("2", "528", false));
	}

	@Test
	void ignoredDuplicateGetsNoEntry() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
		when(loadService.process(FIRST, PROFILES)).thenReturn(Optional.of(new LoadResponse("1", "528", true)));
		when(loadService.process(SECOND, PROFILES)).thenReturn(Optional.empty());

		assertThat(loadListService.processList(List.of(FIRST, SECOND))).containsExactly(new LoadResponse("1", "528", true));
	}

	@Test
	void profilesAreLoadedOnceForTheWholeList() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
		when(loadService.process(any(), any())).thenReturn(Optional.empty());

		loadListService.processList(List.of(FIRST, SECOND, THIRD));

		verify(velocityLimitProfileService, times(1)).loadAll();
		verify(loadService, times(3)).process(any(), any());
	}

	@Test
	void loadsWithTheSameTimeAreInChronologicalOrder() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
		when(loadService.process(any(), any())).thenReturn(Optional.empty());
		LoadRequest sameTimeAsFirst = loadAt("2", "2000-01-01T00:00:00Z");

		assertThat(loadListService.processList(List.of(FIRST, sameTimeAsFirst))).isEmpty();
	}

	@Test
	void listOutOfChronologicalOrderIsRejectedBeforeAnyProcessing() {

		assertThatThrownBy(() -> loadListService.processList(List.of(FIRST, THIRD, SECOND)))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessageContaining("chronological order")
				.hasMessageContaining("loads[2]");
		verifyNoInteractions(loadService, velocityLimitProfileService);
	}

	@Test
	void listLongerThanTheMaximumIsRejectedBeforeAnyProcessing() {

		LoadRequest fourth = loadAt("4", "2000-01-01T03:00:00Z");

		assertThatThrownBy(() -> loadListService.processList(List.of(FIRST, SECOND, THIRD, fourth)))
				.isInstanceOf(InvalidLoadRequestException.class)
				.hasMessage("Load list has 4 loads, the maximum is 3");
		verifyNoInteractions(loadService, velocityLimitProfileService);
	}

	@Test
	void emptyListGivesNoResponse() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);

		assertThat(loadListService.processList(List.of())).isEmpty();
	}

	private static LoadRequest loadAt(String loadId, String time) {

		return new LoadRequest(loadId, "528", new BigDecimal("100.00"), Instant.parse(time));
	}
}
