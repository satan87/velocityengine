package ca.savoini.nicolas.velocityengine.repository;

import ca.savoini.nicolas.velocityengine.entity.FundLoad;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FundLoadRepository extends JpaRepository<FundLoad, Long> {

	/** True when this customer already has a decided (non-ignored) load with this id. */
	boolean existsByCustomerIdAndLoadIdAndStatusNot(Long customerId, String loadId, LoadStatus status);
}
