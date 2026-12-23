package ca.savoini.nicolas.velocityengine.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiKeyPropertiesTest {

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"   "})
	void missingKeyIsRefusedAtStartup(String value) {

		assertThatThrownBy(() -> new ApiKeyProperties(value, List.of("/api/")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("api-key.value");
	}

	@Test
	void missingProtectedPathIsRefusedAtStartup() {

		assertThatThrownBy(() -> new ApiKeyProperties("key", null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("protected-path-prefixes");
	}

	@Test
	void pathUnderAProtectedPrefixIsProtected() {

		ApiKeyProperties properties = new ApiKeyProperties("key", List.of("/api/"));

		assertThat(properties.isProtected("/api/load")).isTrue();
		assertThat(properties.isProtected("/api/file/file-import")).isTrue();
		assertThat(properties.isProtected("/actuator/health")).isFalse();
	}
}
