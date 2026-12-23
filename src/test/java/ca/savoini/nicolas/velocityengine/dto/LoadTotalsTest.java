package ca.savoini.nicolas.velocityengine.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class LoadTotalsTest {

	@Test
	void missingAmountIsZero() {

		assertThat(new LoadTotals(0L, null).loadAmount()).isEqualByComparingTo(BigDecimal.ZERO);
	}

	@Test
	void amountIsKeptWhenPresent() {

		assertThat(new LoadTotals(2L, new BigDecimal("4999.00")).loadAmount()).isEqualByComparingTo("4999.00");
	}
}
