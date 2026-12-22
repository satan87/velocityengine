package ca.savoini.nicolas.velocityengine.repository;

import ca.savoini.nicolas.velocityengine.entity.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {

	/**
	 * Finds a customer and locks its row ({@code SELECT ... FOR UPDATE}) until the end of the
	 * transaction, so two loads of the same customer are never decided at the same time.
	 * Must be called inside a transaction.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Customer> findByCustomerId(String customerId);
}
