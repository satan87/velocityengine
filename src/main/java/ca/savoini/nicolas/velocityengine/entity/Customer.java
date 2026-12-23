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

/**
 * A customer seen in a load attempt.
 * Audit columns are managed by the database and are not mapped.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "customer")
public class Customer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** External customer identifier, as received in the payload. */
	@NotNull
	@Column(name = "customer_id", length = 50, unique = true)
	private String customerId;

	/** Velocity limit profile of the customer; null means the DEFAULT profile. */
	@Column(name = "velocity_limit_profile_id")
	private Long velocityLimitProfileId;
}
