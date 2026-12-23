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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoadServiceTest {

	private static final String SPAN_ID = "span-1";
	private static final VelocityLimits DEFAULT_LIMITS = new VelocityLimits(new BigDecimal("5000.00"), new BigDecimal("20000.00"), 3);
	private static final VelocityLimits PREMIUM_LIMITS = new VelocityLimits(new BigDecimal("10000.00"), new BigDecimal("50000.00"), 5);
	private static final VelocityLimitProfiles PROFILES = new VelocityLimitProfiles(DEFAULT_LIMITS, Map.of(1L, DEFAULT_LIMITS, 2L, PREMIUM_LIMITS));
	private static final LoadRequest LOAD_REQUEST = new LoadRequest(
			"15887", "528", new BigDecimal("3318.47"), Instant.parse("2000-01-01T00:00:00Z"));

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private FundLoadRepository fundLoadRepository;

	@Mock
	private VelocityLimitService velocityLimitService;

	@Mock
	private VelocityLimitProfileService velocityLimitProfileService;

	@InjectMocks
	private LoadService loadService;

	@BeforeEach
	void setUp() {

		MDC.put(TraceContext.SPAN_ID_KEY, SPAN_ID);
	}

	@AfterEach
	void clearMdc() {

		MDC.clear();
	}

	@Test
	void newCustomerIsCreated() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.empty());
		when(customerRepository.save(any(Customer.class))).thenReturn(customer(10L, "528"));

		loadService.process(LOAD_REQUEST, PROFILES);

		ArgumentCaptor<Customer> savedCustomer = ArgumentCaptor.forClass(Customer.class);
		verify(customerRepository).save(savedCustomer.capture());
		assertThat(savedCustomer.getValue().getCustomerId()).isEqualTo("528");
	}

	@Test
	void existingCustomerIsReused() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));

		loadService.process(LOAD_REQUEST, PROFILES);

		verify(customerRepository, never()).save(any(Customer.class));
	}

	@Test
	void loadIsSavedAsAcceptedWithRequestValuesAndSpanId() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));

		loadService.process(LOAD_REQUEST, PROFILES);

		ArgumentCaptor<FundLoad> savedLoad = ArgumentCaptor.forClass(FundLoad.class);
		verify(fundLoadRepository).save(savedLoad.capture());
		FundLoad fundLoad = savedLoad.getValue();
		assertThat(fundLoad.getSpanId()).isEqualTo(SPAN_ID);
		assertThat(fundLoad.getLoadId()).isEqualTo("15887");
		assertThat(fundLoad.getCustomerId()).isEqualTo(10L);
		assertThat(fundLoad.getLoadAmount()).isEqualByComparingTo("3318.47");
		assertThat(fundLoad.getLoadTime()).isEqualTo(Instant.parse("2000-01-01T00:00:00Z"));
		assertThat(fundLoad.getStatus()).isEqualTo(LoadStatus.ACCEPTED);
		assertThat(fundLoad.getDenialReason()).isNull();
	}

	@Test
	void responseIsAccepted() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));

		Optional<LoadResponse> loadResponse = loadService.process(LOAD_REQUEST, PROFILES);

		assertThat(loadResponse).contains(new LoadResponse("15887", "528", true));
	}

	@Test
	void duplicateIsCheckedAgainstDecidedLoadsOfTheSameCustomer() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));

		loadService.process(LOAD_REQUEST, PROFILES);

		verify(fundLoadRepository).existsByCustomerIdAndLoadIdAndStatusNot(10L, "15887", LoadStatus.IGNORED);
	}

	@Test
	void duplicateIsSavedAsIgnoredAndGetsNoResponse() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));
		when(fundLoadRepository.existsByCustomerIdAndLoadIdAndStatusNot(10L, "15887", LoadStatus.IGNORED)).thenReturn(true);

		Optional<LoadResponse> loadResponse = loadService.process(LOAD_REQUEST, PROFILES);

		ArgumentCaptor<FundLoad> savedLoad = ArgumentCaptor.forClass(FundLoad.class);
		verify(fundLoadRepository).save(savedLoad.capture());
		assertThat(loadResponse).isEmpty();
		assertThat(savedLoad.getValue().getStatus()).isEqualTo(LoadStatus.IGNORED);
		assertThat(savedLoad.getValue().getLoadAmount()).isEqualByComparingTo("3318.47");
	}

	@Test
	void loadBreakingALimitIsSavedAsDeniedWithTheReason() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));
		when(velocityLimitService.findDenialReason(10L, LOAD_REQUEST, DEFAULT_LIMITS)).thenReturn(Optional.of(DenialReason.DAILY_COUNT));

		Optional<LoadResponse> loadResponse = loadService.process(LOAD_REQUEST, PROFILES);

		ArgumentCaptor<FundLoad> savedLoad = ArgumentCaptor.forClass(FundLoad.class);
		verify(fundLoadRepository).save(savedLoad.capture());
		assertThat(loadResponse).contains(new LoadResponse("15887", "528", false));
		assertThat(savedLoad.getValue().getStatus()).isEqualTo(LoadStatus.DENIED);
		assertThat(savedLoad.getValue().getDenialReason()).isEqualTo(DenialReason.DAILY_COUNT);
	}

	@Test
	void duplicateIsNotCheckedAgainstLimits() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));
		when(fundLoadRepository.existsByCustomerIdAndLoadIdAndStatusNot(10L, "15887", LoadStatus.IGNORED)).thenReturn(true);

		loadService.process(LOAD_REQUEST, PROFILES);

		verify(velocityLimitService, never()).findDenialReason(any(), any(), any());
	}

	@Test
	void customerWithoutProfileIsCheckedAgainstDefaultLimits() {

		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(customer(10L, "528")));

		loadService.process(LOAD_REQUEST, PROFILES);

		verify(velocityLimitService).findDenialReason(10L, LOAD_REQUEST, DEFAULT_LIMITS);
	}

	@Test
	void customerWithProfileIsCheckedAgainstItsProfileLimits() {

		Customer premiumCustomer = Customer.builder().id(10L).customerId("528").velocityLimitProfileId(2L).build();
		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(premiumCustomer));

		loadService.process(LOAD_REQUEST, PROFILES);

		verify(velocityLimitService).findDenialReason(10L, LOAD_REQUEST, PREMIUM_LIMITS);
	}

	@Test
	void singleLoadUsesTheProfilesLoadedForItsRequest() {

		when(velocityLimitProfileService.loadAll()).thenReturn(PROFILES);
		Customer premiumCustomer = Customer.builder().id(10L).customerId("528").velocityLimitProfileId(2L).build();
		when(customerRepository.findByCustomerId("528")).thenReturn(Optional.of(premiumCustomer));

		Optional<LoadResponse> loadResponse = loadService.process(LOAD_REQUEST);

		assertThat(loadResponse).contains(new LoadResponse("15887", "528", true));
		verify(velocityLimitService).findDenialReason(10L, LOAD_REQUEST, PREMIUM_LIMITS);
	}

	private static Customer customer(Long id, String customerId) {

		return Customer.builder().id(id).customerId(customerId).build();
	}
}
