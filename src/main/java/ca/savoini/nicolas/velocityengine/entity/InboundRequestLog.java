package ca.savoini.nicolas.velocityengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * One inbound HTTP request, written by the request-logging filter.
 * Audit columns are managed by the database and are not mapped.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "inbound_request_log")
public class InboundRequestLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@NotNull
	@Column(name = "trace_id", length = 36)
	private String traceId;

	@NotNull
	@Column(name = "span_id", length = 36)
	private String spanId;

	@NotNull
	@Column(name = "http_method", length = 10)
	private String httpMethod;

	@NotNull
	@Column(name = "url_path", length = 2048)
	private String urlPath;

	@Column(name = "query_string", length = 4096)
	private String queryString;

	@Column(name = "content_type")
	private String contentType;

	@Column(name = "client_ip", length = 45)
	private String clientIp;

	@Column(name = "request_headers", columnDefinition = "TEXT")
	private String requestHeaders;

	@Column(name = "request_body", columnDefinition = "TEXT")
	private String requestBody;

	@Column(name = "response_status")
	private Short responseStatus;

	@Column(name = "response_body", columnDefinition = "TEXT")
	private String responseBody;

	@NotNull
	@Column(name = "received_at")
	private Instant receivedAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	@Column(name = "duration_ms")
	private Long durationMs;

	/** Records the response once the request has been handled. */
	public void complete(Short responseStatus, String responseBody, Instant completedAt) {

		this.responseStatus = responseStatus;
		this.responseBody = responseBody;
		this.completedAt = completedAt;
		this.durationMs = completedAt.toEpochMilli() - receivedAt.toEpochMilli();
	}
}
