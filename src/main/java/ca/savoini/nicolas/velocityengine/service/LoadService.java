package ca.savoini.nicolas.velocityengine.service;

import ca.savoini.nicolas.velocityengine.dto.LoadRequest;
import ca.savoini.nicolas.velocityengine.dto.LoadResponse;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimitProfiles;
import ca.savoini.nicolas.velocityengine.dto.VelocityLimits;
import ca.savoini.nicolas.velocityengine.entity.Customer;
import ca.savoini.nicolas.velocityengine.entity.FundLoad;
import ca.savoini.nicolas.velocityengine.enums.DenialReason;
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
	private final VelocityLimitService velocityLimitService;
	private final VelocityLimitProfileService velocityLimitProfileService;

	/**
	 * Decides one load attempt on its own (e.g. from the API): loads the limit profiles, then
	 * decides the load like {@link #process(LoadRequest, VelocityLimitProfiles)}.
	 * <p>
	 * {@code @Transactional} here too: the call to the other method does not go through the
	 * Spring proxy, so its annotation would not apply.
	 */
	@Transactional
	public Optional<LoadResponse> process(LoadRequest loadRequest) {

		return process(loadRequest, velocityLimitProfileService.loadAll());
	}

	/**
	 * Decides one load attempt.
	 *
	 * Steps: lock or create the customer, ignore duplicates, check the velocity limits,
	 * then record the load as ACCEPTED or DENIED.
	 *
	 * @param velocityLimitProfiles snapshot of all limit profiles, loaded once by the caller
	 * @return the decision, or empty when the load is a duplicate (same load id already
	 * decided for this customer): duplicates are recorded as IGNORED and get no response
	 */
	@Transactional
	public Optional<LoadResponse> process(LoadRequest loadRequest, VelocityLimitProfiles velocityLimitProfiles) {

		Customer customer = findOrCreateCustomer(loadRequest.customerId());
		if (isDuplicate(customer, loadRequest)) {
			saveLoad(customer, loadRequest, LoadStatus.IGNORED, null);
			log.info("Duplicate load ignored [loadId={}, customerId={}]",
					loadRequest.loadId(), loadRequest.customerId());
			return Optional.empty();
		}
		VelocityLimits limits = velocityLimitProfiles.limitsFor(customer.getVelocityLimitProfileId());
		Optional<DenialReason> denialReason = velocityLimitService.findDenialReason(customer.getId(), loadRequest, limits);
		if (denialReason.isPresent()) {
			saveLoad(customer, loadRequest, LoadStatus.DENIED, denialReason.get());
			log.info("Load denied [loadId={}, customerId={}, loadAmount={}, denialReason={}]",
					loadRequest.loadId(), loadRequest.customerId(), loadRequest.loadAmount(), denialReason.get());
			return Optional.of(new LoadResponse(loadRequest.loadId(), loadRequest.customerId(), false));
		}
		saveLoad(customer, loadRequest, LoadStatus.ACCEPTED, null);
		log.info("Load accepted [loadId={}, customerId={}, loadAmount={}]",
				loadRequest.loadId(), loadRequest.customerId(), loadRequest.loadAmount());
		return Optional.of(new LoadResponse(loadRequest.loadId(), loadRequest.customerId(), true));
	}

	private boolean isDuplicate(Customer customer, LoadRequest loadRequest) {

		return fundLoadRepository.existsByCustomerIdAndLoadIdAndStatusNot(
				customer.getId(), loadRequest.loadId(), LoadStatus.IGNORED);
	}

	private void saveLoad(Customer customer, LoadRequest loadRequest, LoadStatus status, DenialReason denialReason) {

		fundLoadRepository.save(FundLoad.builder()
				.spanId(TraceContext.currentSpanId())
				.loadId(loadRequest.loadId())
				.customerId(customer.getId())
				.loadAmount(loadRequest.loadAmount())
				.loadTime(loadRequest.loadTime())
				.status(status)
				.denialReason(denialReason)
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
