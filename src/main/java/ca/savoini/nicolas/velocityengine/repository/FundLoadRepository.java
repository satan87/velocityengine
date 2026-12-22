package ca.savoini.nicolas.velocityengine.repository;

import ca.savoini.nicolas.velocityengine.entity.FundLoad;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface FundLoadRepository extends JpaRepository<FundLoad, Long> {

	/** True when this customer already has a decided (non-ignored) load with this id. */
	boolean existsByCustomerIdAndLoadIdAndStatusNot(Long customerId, String loadId, LoadStatus status);

	/** Number of loads of a customer with the given status, in [startInclusive, endExclusive). */
	@Query("""
			SELECT COUNT(fundLoad)
			FROM FundLoad fundLoad
			WHERE fundLoad.customerId = :customerId
			  AND fundLoad.status = :status
			  AND fundLoad.loadTime >= :startInclusive
			  AND fundLoad.loadTime < :endExclusive
			""")
	long countLoads(@Param("customerId") Long customerId,
					@Param("status") LoadStatus status,
					@Param("startInclusive") Instant startInclusive,
					@Param("endExclusive") Instant endExclusive);
}
