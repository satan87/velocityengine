package ca.savoini.nicolas.velocityengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * A set of velocity limits shared by the customers assigned to it.
 * Reference data: rows are created by Flyway scripts, not by the application, so the id
 * has no generation strategy. Audit columns are managed by the database and are not mapped.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "velocity_limit_profile")
public class VelocityLimitProfile {

	@Id
	private Long id;

	@NotNull
	@Column(name = "profile_code", length = 50, unique = true)
	private String profileCode;

	@Column(name = "description")
	private String description;

	@NotNull
	@Column(name = "daily_amount_limit", precision = 19, scale = 2)
	private BigDecimal dailyAmountLimit;

	@NotNull
	@Column(name = "weekly_amount_limit", precision = 19, scale = 2)
	private BigDecimal weeklyAmountLimit;

	@NotNull
	@Column(name = "daily_count_limit")
	private Integer dailyCountLimit;
}
