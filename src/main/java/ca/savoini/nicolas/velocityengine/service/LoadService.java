package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.entity.Customer;
import ca.savoini.nicolas.velocityengine.entity.FundLoad;
import ca.savoini.nicolas.velocityengine.enums.LoadStatus;
import ca.savoini.nicolas.velocityengine.repository.CustomerRepository;
import ca.savoini.nicolas.velocityengine.repository.FundLoadRepository;
import ca.savoini.nicolas.velocityengine.tracing.TraceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Decides and records one load attempt. Knows nothing about where the load came from
 * (file, API): callers pass a validated {@link LoadRequest}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoadService {

	private final CustomerRepository customerRepository;
	private final FundLoadRepository fundLoadRepository;

	/**
	 * Decides one load attempt.
	 *
	 * @return the decision, or empty when the load is a duplicate (same load id already
	 * decided for this customer): duplicates are recorded as IGNORED and get no response
	 */
	@Transactional
	public Optional<LoadResponse> process(LoadRequest loadRequest) {

		Customer customer = findOrCreateCustomer(loadRequest.customerId());
		if (isDuplicate(customer, loadRequest)) {
			saveLoad(customer, loadRequest, LoadStatus.IGNORED);
			log.info("Duplicate load ignored [loadId={}, customerId={}]",
					loadRequest.loadId(), loadRequest.customerId());
			return Optional.empty();
		}
		saveLoad(customer, loadRequest, LoadStatus.ACCEPTED);
		log.info("Load accepted [loadId={}, customerId={}, loadAmount={}]",
				loadRequest.loadId(), loadRequest.customerId(), loadRequest.loadAmount());
		return Optional.of(new LoadResponse(loadRequest.loadId(), loadRequest.customerId(), true));
	}

	private boolean isDuplicate(Customer customer, LoadRequest loadRequest) {

		return fundLoadRepository.existsByCustomerIdAndLoadIdAndStatusNot(
				customer.getId(), loadRequest.loadId(), LoadStatus.IGNORED);
	}

	private void saveLoad(Customer customer, LoadRequest loadRequest, LoadStatus status) {

		fundLoadRepository.save(FundLoad.builder()
				.spanId(TraceContext.currentSpanId())
				.loadId(loadRequest.loadId())
				.customerId(customer.getId())
				.loadAmount(loadRequest.loadAmount())
				.loadTime(loadRequest.loadTime())
				.status(status)
				.build());
	}

	private Customer findOrCreateCustomer(String customerId) {

		return customerRepository.findByCustomerId(customerId)
				.orElseGet(() -> {
					Customer customer = customerRepository.save(Customer.builder().customerId(customerId).build());
					log.info("Customer created [customerId={}, id={}]", customerId, customer.getId());
					return customer;
				});
	}
}
