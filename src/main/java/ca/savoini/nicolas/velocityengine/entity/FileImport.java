package ca.savoini.nicolas.velocityengine.entity;

import ca.savoini.nicolas.velocityengine.enums.FileStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A file submitted through the file import API, with its processing status and counters.
 * Audit columns are managed by the database and are not mapped.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "file_import")
public class FileImport {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Span id of the HTTP request that created this row (inbound_request_log.span_id). */
	@NotNull
	@Column(name = "span_id", length = 36)
	private String spanId;

	@NotNull
	@Column(name = "file_name")
	private String fileName;

	@NotNull
	@Builder.Default
	@Enumerated(EnumType.STRING)
	@Column(name = "file_status", length = 20)
	private FileStatus fileStatus = FileStatus.RUNNING;

	@NotNull
	@Column(name = "started_at")
	private Instant startedAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	@NotNull
	@Builder.Default
	@Column(name = "total_lines")
	private Integer totalLines = 0;

	@NotNull
	@Builder.Default
	@Column(name = "accepted_count")
	private Integer acceptedCount = 0;

	@NotNull
	@Builder.Default
	@Column(name = "denied_count")
	private Integer deniedCount = 0;

	@NotNull
	@Builder.Default
	@Column(name = "ignored_count")
	private Integer ignoredCount = 0;

	@NotNull
	@Builder.Default
	@Column(name = "error_count")
	private Integer errorCount = 0;

	@Column(name = "error_message", columnDefinition = "TEXT")
	private String errorMessage;

	/** Marks the import as completed with its final counters. */
	public void complete(int totalLines, int acceptedCount, int deniedCount, int ignoredCount,
						 int errorCount, Instant endedAt) {

		this.totalLines = totalLines;
		this.acceptedCount = acceptedCount;
		this.deniedCount = deniedCount;
		this.ignoredCount = ignoredCount;
		this.errorCount = errorCount;
		this.endedAt = endedAt;
		this.fileStatus = FileStatus.COMPLETED;
	}

	/** Marks the whole import as failed. */
	public void fail(String errorMessage, Instant endedAt) {

		this.errorMessage = errorMessage;
		this.endedAt = endedAt;
		this.fileStatus = FileStatus.FAILED;
	}
}
