package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.entity.FileImport;
import ca.savoini.nicolas.velocityengine.exception.InvalidLoadRequestException;
import ca.savoini.nicolas.velocityengine.parser.LoadRequestParser;
import ca.savoini.nicolas.velocityengine.repository.FileImportRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Processes an uploaded file of load attempts, one JSON payload per line, and records
 * the import in {@code file_import}. Each line is parsed, then decided by {@link LoadService};
 * this service writes only to {@code file_import}. Velocity limit profiles are read once per file.
 * <p>
 * The import row is saved as RUNNING before reading the file, then closed as COMPLETED
 * or FAILED, so a failed or interrupted import stays visible.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileImportService {

	private final FileImportRepository fileImportRepository;
	private final LoadRequestParser loadRequestParser;
	private final LoadService loadService;
	private final VelocityLimitProfileService velocityLimitProfileService;

	/**
	 * @return one response per processed line, in input order (invalid lines and ignored duplicates produce none)
	 */
	public List<LoadResponse> importFile(MultipartFile file) {

		FileImport fileImport = fileImportRepository.save(FileImport.builder()
				.spanId(TraceContext.currentSpanId())
				.fileName(Objects.requireNonNullElse(file.getOriginalFilename(), ""))
				.startedAt(Instant.now())
				.build());
		log.info("File import started [fileImportId={}, fileName={}]",
				fileImport.getId(), fileImport.getFileName());
		try {
			VelocityLimitProfiles velocityLimitProfiles = velocityLimitProfileService.loadAll();
			ImportProgress progress = processLines(file, fileImport.getId(), velocityLimitProfiles);
			fileImport.complete(progress.totalLines, progress.acceptedCount, progress.deniedCount,
					progress.ignoredCount, progress.errorCount, Instant.now());
			fileImportRepository.save(fileImport);
			log.info("File import completed [fileImportId={}, totalLines={}, accepted={}, denied={}, ignored={}, errors={}]",
					fileImport.getId(), progress.totalLines, progress.acceptedCount, progress.deniedCount, progress.ignoredCount, progress.errorCount);
			return progress.loadResponses;
		} catch (IOException exception) {
			markFailed(fileImport, exception);
			throw new UncheckedIOException("Could not read uploaded file", exception);
		} catch (RuntimeException exception) {
			markFailed(fileImport, exception);
			throw exception;
		}
	}

	private ImportProgress processLines(MultipartFile file, Long fileImportId, VelocityLimitProfiles velocityLimitProfiles)
			throws IOException {

		ImportProgress progress = new ImportProgress();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
			int lineNumber = 0;
			String line;
			while ((line = reader.readLine()) != null) {
				lineNumber++;
				if (line.isBlank()) {
					continue;
				}
				progress.totalLines++;
				processLine(line, lineNumber, fileImportId, velocityLimitProfiles, progress);
			}
		}
		return progress;
	}

	private void processLine(String line, int lineNumber, Long fileImportId, VelocityLimitProfiles velocityLimitProfiles,
							 ImportProgress progress) {

		try {
			Optional<LoadResponse> decision = loadService.process(loadRequestParser.parse(line), velocityLimitProfiles);
			if (decision.isEmpty()) {
				progress.ignoredCount++;
				return;
			}
			LoadResponse loadResponse = decision.get();
			progress.loadResponses.add(loadResponse);
			if (loadResponse.accepted()) {
				progress.acceptedCount++;
			} else {
				progress.deniedCount++;
			}
		} catch (InvalidLoadRequestException exception) {
			progress.errorCount++;
			log.warn("Invalid line skipped [fileImportId={}, lineNumber={}, reason={}]",
					fileImportId, lineNumber, exception.getMessage());
		}
	}

	private void markFailed(FileImport fileImport, Exception exception) {

		fileImport.fail(exception.getMessage(), Instant.now());
		fileImportRepository.save(fileImport);
		log.error("File import failed [fileImportId={}]", fileImport.getId(), exception);
	}

	/** Counters and responses accumulated while reading one file. */
	private static final class ImportProgress {

		private final List<LoadResponse> loadResponses = new ArrayList<>();
		private int totalLines;
		private int acceptedCount;
		private int deniedCount;
		private int ignoredCount;
		private int errorCount;
	}
}
