package ca.savoini.nicolas.velocityengine.entity;

import ca.savoini.nicolas.velocityengine.enums.FileStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class FileImportTest {

	private static final Instant STARTED_AT = Instant.parse("2026-01-01T10:00:00Z");
	private static final Instant ENDED_AT = Instant.parse("2026-01-01T10:00:05Z");

	@Test
	void newImportStartsAsRunningWithZeroCounters() {

		FileImport fileImport = newFileImport();

		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.RUNNING);
		assertThat(fileImport.getTotalLines()).isZero();
		assertThat(fileImport.getAcceptedCount()).isZero();
		assertThat(fileImport.getDeniedCount()).isZero();
		assertThat(fileImport.getIgnoredCount()).isZero();
		assertThat(fileImport.getErrorCount()).isZero();
		assertThat(fileImport.getEndedAt()).isNull();
	}

	@Test
	void completeSetsCountersEndTimeAndStatus() {

		FileImport fileImport = newFileImport();

		fileImport.complete(10, 6, 2, 1, 1, ENDED_AT);

		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.COMPLETED);
		assertThat(fileImport.getTotalLines()).isEqualTo(10);
		assertThat(fileImport.getAcceptedCount()).isEqualTo(6);
		assertThat(fileImport.getDeniedCount()).isEqualTo(2);
		assertThat(fileImport.getIgnoredCount()).isEqualTo(1);
		assertThat(fileImport.getErrorCount()).isEqualTo(1);
		assertThat(fileImport.getEndedAt()).isEqualTo(ENDED_AT);
	}

	@Test
	void failSetsErrorMessageEndTimeAndStatus() {

		FileImport fileImport = newFileImport();

		fileImport.fail("disk error", ENDED_AT);

		assertThat(fileImport.getFileStatus()).isEqualTo(FileStatus.FAILED);
		assertThat(fileImport.getErrorMessage()).isEqualTo("disk error");
		assertThat(fileImport.getEndedAt()).isEqualTo(ENDED_AT);
	}

	private FileImport newFileImport() {

		return FileImport.builder()
				.spanId("span-1")
				.fileName("input.txt")
				.startedAt(STARTED_AT)
				.build();
	}
}
