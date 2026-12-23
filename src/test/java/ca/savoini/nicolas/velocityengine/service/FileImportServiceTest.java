package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.entity.FileImport;
import ca.savoini.nicolas.velocityengine.enums.FileStatus;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import ca.savoini.nicolas.velocityengine.parser.LoadRequestParser;
import ca.savoini.nicolas.velocityengine.repository.FileImportRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileImportServiceTest {

	private static final String SPAN_ID = "span-1";
	private static final VelocityLimitProfiles PROFILES = new VelocityLimitProfiles(
			new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3), Map.of());

	@Mock
	private FileImportRepository fileImportRepository;

	@Mock
	private LoadRequestParser loadRequestParser;

	@Mock
	private LoadService loadService;

	@Mock
	private VelocityLimitProfileService velocityLimitProfileService;

	@InjectMocks
	private FileImportService fileImportService;

	@BeforeEach
	void setUp() {

		MDC.put(TraceContext.SPAN_ID_KEY, SPAN_ID);
		when(fileImportRepository.save(any(FileImport.class))).then(returnsFirstArg());
		lenient().when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
	}

	@AfterEach
	void clearMdc() {

		MDC.clear();
	}

	@Test
	void emptyFileIsCompletedWithZeroLinesAndNoResponse() {

		List<LoadResponse> loadResponses = fileImportService.importFile(file("empty.txt", ""));

		FileImport fileImport = lastSavedFileImport();
		assertThat(loadResponses).isEmpty();
		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.COMPLETED);
		assertThat(fileImport.getTotalLines()).isZero();
		assertThat(fileImport.getEndedAt()).isAfterOrEqualTo(fileImport.getStartedAt());
		verify(loadService, never()).process(any(), any());
	}

	@Test
	void importIsRecordedWithFileNameAndCurrentSpanId() {

		fileImportService.importFile(file("input.txt", ""));

		FileImport fileImport = lastSavedFileImport();
		assertThat(fileImport.getFileName()).isEqualTo("input.txt");
		assertThat(fileImport.getSpanId()).isEqualTo(SPAN_ID);
	}

	@Test
	void eachLineIsParsedAndProcessedInOrder() {

		LoadRequest firstRequest = loadRequest("1");
		LoadRequest secondRequest = loadRequest("2");
		when(loadRequestParser.parse("line one")).thenReturn(firstRequest);
		when(loadRequestParser.parse("line two")).thenReturn(secondRequest);
		when(loadService.process(firstRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("1", "528", true)));
		when(loadService.process(secondRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("2", "528", false)));

		List<LoadResponse> loadResponses = fileImportService.importFile(file("input.txt", "line one\nline two\n"));

		FileImport fileImport = lastSavedFileImport();
		assertThat(loadResponses).containsExactly(new LoadResponse("1", "528", true), new LoadResponse("2", "528", false));
		assertThat(fileImport.getTotalLines()).isEqualTo(2);
		assertThat(fileImport.getAcceptedCount()).isEqualTo(1);
		assertThat(fileImport.getDeniedCount()).isEqualTo(1);
		assertThat(fileImport.getErrorCount()).isZero();
	}

	@Test
	void ignoredDuplicateIsCountedAndGetsNoResponse() {

		LoadRequest firstRequest = loadRequest("1");
		LoadRequest duplicateRequest = loadRequest("1");
		when(loadRequestParser.parse("line one")).thenReturn(firstRequest);
		when(loadRequestParser.parse("line one again")).thenReturn(duplicateRequest);
		when(loadService.process(firstRequest, PROFILES))
				.thenReturn(Optional.of(new LoadResponse("1", "528", true)))
				.thenReturn(Optional.empty());

		List<LoadResponse> loadResponses = fileImportService.importFile(file("input.txt", "line one\nline one again\n"));

		FileImport fileImport = lastSavedFileImport();
		assertThat(loadResponses).containsExactly(new LoadResponse("1", "528", true));
		assertThat(fileImport.getTotalLines()).isEqualTo(2);
		assertThat(fileImport.getAcceptedCount()).isEqualTo(1);
		assertThat(fileImport.getIgnoredCount()).isEqualTo(1);
	}

	@Test
	void velocityLimitProfilesAreLoadedOnceForTheWholeFile() {

		LoadRequest firstRequest = loadRequest("1");
		LoadRequest secondRequest = loadRequest("2");
		when(loadRequestParser.parse("line one")).thenReturn(firstRequest);
		when(loadRequestParser.parse("line two")).thenReturn(secondRequest);
		when(loadService.process(firstRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("1", "528", true)));
		when(loadService.process(secondRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("2", "528", true)));

		fileImportService.importFile(file("input.txt", "line one\nline two\n"));

		verify(velocityLimitProfileService, times(1)).loadAll();
	}

	@Test
	void blankLinesAreSkippedAndNotCounted() {

		LoadRequest loadRequest = loadRequest("1");
		when(loadRequestParser.parse("line one")).thenReturn(loadRequest);
		when(loadService.process(loadRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("1", "528", true)));

		fileImportService.importFile(file("input.txt", "\n   \nline one\n\n"));

		assertThat(lastSavedFileImport().getTotalLines()).isEqualTo(1);
		verify(loadRequestParser, times(1)).parse(any());
	}

	@Test
	void invalidLineIsCountedAsErrorAndProcessingContinues() {

		LoadRequest validRequest = loadRequest("2");
		when(loadRequestParser.parse("bad line")).thenThrow(new InvalidLoadRequestException("Load request is not valid JSON"));
		when(loadRequestParser.parse("good line")).thenReturn(validRequest);
		when(loadService.process(validRequest, PROFILES)).thenReturn(Optional.of(new LoadResponse("2", "528", true)));

		List<LoadResponse> loadResponses = fileImportService.importFile(file("input.txt", "bad line\ngood line\n"));

		FileImport fileImport = lastSavedFileImport();
		assertThat(loadResponses).containsExactly(new LoadResponse("2", "528", true));
		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.COMPLETED);
		assertThat(fileImport.getTotalLines()).isEqualTo(2);
		assertThat(fileImport.getAcceptedCount()).isEqualTo(1);
		assertThat(fileImport.getErrorCount()).isEqualTo(1);
	}

	@Test
	void missingFileNameIsRecordedAsEmpty() throws IOException {

		MultipartFile file = mock(MultipartFile.class);
		when(file.getOriginalFilename()).thenReturn(null);
		when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));

		fileImportService.importFile(file);

		assertThat(lastSavedFileImport().getFileName()).isEmpty();
	}

	@Test
	void unreadableFileMarksTheImportAsFailed() throws IOException {

		MultipartFile file = mock(MultipartFile.class);
		when(file.getOriginalFilename()).thenReturn("broken.txt");
		when(file.getInputStream()).thenThrow(new IOException("disk error"));

		assertThatThrownBy(() -> fileImportService.importFile(file))
				.isInstanceOf(UncheckedIOException.class);
		FileImport fileImport = lastSavedFileImport();
		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.FAILED);
		assertThat(fileImport.getErrorMessage()).isEqualTo("disk error");
	}

	@Test
	void unexpectedProcessingErrorMarksTheImportAsFailedAndIsRethrown() {

		LoadRequest loadRequest = loadRequest("1");
		when(loadRequestParser.parse("line one")).thenReturn(loadRequest);
		when(loadService.process(loadRequest, PROFILES)).thenThrow(new IllegalStateException("database down"));

		assertThatThrownBy(() -> fileImportService.importFile(file("input.txt", "line one\n")))
				.isInstanceOf(IllegalStateException.class);
		FileImport fileImport = lastSavedFileImport();
		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.FAILED);
		assertThat(fileImport.getErrorMessage()).isEqualTo("database down");
	}

	private FileImport lastSavedFileImport() {

		ArgumentCaptor<FileImport> savedFileImport = ArgumentCaptor.forClass(FileImport.class);
		verify(fileImportRepository, times(2)).save(savedFileImport.capture());
		return savedFileImport.getValue();
	}

	private static MockMultipartFile file(String fileName, String content) {

		return new MockMultipartFile("file", fileName, "text/plain", content.getBytes(StandardCharsets.UTF_8));
	}

	private static LoadRequest loadRequest(String loadId) {

		return new LoadRequest(loadId, "528", new BigDecimal("100.00"), Instant.parse("2000-01-01T00:00:00Z"));
	}
}
