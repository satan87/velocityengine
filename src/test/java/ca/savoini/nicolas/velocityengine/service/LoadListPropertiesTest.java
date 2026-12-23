package ca.savoini.nicolas.velocityengine.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoadListPropertiesTest {

	@Test
	void positiveMaximumIsKept() {

		assertThat(new LoadListProperties(1000).maximumLoads()).isEqualTo(1000);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	void maximumThatIsNotPositiveIsRefusedAtStartup(int maximumLoads) {

		assertThatThrownBy(() -> new LoadListProperties(maximumLoads)).isInstanceOf(IllegalArgumentException.class);
	}
}
