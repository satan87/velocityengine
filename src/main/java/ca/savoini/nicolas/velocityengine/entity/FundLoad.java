package ca.savoini.nicolas.velocityengine.entity;

import ca.savoini.nicolas.velocityengine.enums.DenialReason;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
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

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A load attempt, whatever its outcome (accepted, denied or ignored).
 * Audit columns are managed by the database and are not mapped.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "fund_load")
public class FundLoad {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Span id of the HTTP request that created this row (inbound_request_log.span_id). */
	@NotNull
	@Column(name = "span_id", length = 36)
	private String spanId;

	/** Load identifier from the payload. */
	@NotNull
	@Column(name = "load_id", length = 50)
	private String loadId;

	/** Internal customer id (customer.id). */
	@NotNull
	@Column(name = "customer_id")
	private Long customerId;

	@NotNull
	@Column(name = "load_amount", precision = 19, scale = 2)
	private BigDecimal loadAmount;

	@NotNull
	@Column(name = "load_time")
	private Instant loadTime;

	@NotNull
	@Enumerated(EnumType.STRING)
	@Column(name = "status", length = 10)
	private LoadStatus status;

	/** Set only when {@link #status} is {@link LoadStatus#DENIED}. */
	@Enumerated(EnumType.STRING)
	@Column(name = "denial_reason", length = 30)
	private DenialReason denialReason;

}
