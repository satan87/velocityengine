package ca.savoini.nicolas.velocityengine.requestlog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InboundRequestLogPropertiesTest {

	private final InboundRequestLogProperties properties = new InboundRequestLogProperties(List.of("/api/"), List.of("/api/file/"));

	@Test
	void pathUnderAnIncludedPrefixIsRecorded() {

		assertThat(properties.isRecorded("/api/load")).isTrue();
	}

	@Test
	void pathUnderAnExcludedPrefixIsNotRecorded() {

		assertThat(properties.isRecorded("/api/file/file-import")).isFalse();
	}

	@Test
	void pathOutsideEveryIncludedPrefixIsNotRecorded() {

		assertThat(properties.isRecorded("/actuator/health")).isFalse();
	}

	@Test
	void missingConfigurationRecordsNothing() {

		InboundRequestLogProperties emptyProperties = new InboundRequestLogProperties(null, null);

		assertThat(emptyProperties.isRecorded("/api/load")).isFalse();
	}

	@Test
	void excludedPrefixCanBeRemovedByConfiguration() {

		InboundRequestLogProperties allApiCalls = new InboundRequestLogProperties(List.of("/api/"), List.of());

		assertThat(allApiCalls.isRecorded("/api/file/file-import")).isTrue();
	}

	@Test
	void blankExcludedPrefixExcludesNothing() {

		InboundRequestLogProperties blankExclusion = new InboundRequestLogProperties(List.of("/api/"), List.of(""));

		assertThat(blankExclusion.isRecorded("/api/file/file-import")).isTrue();
	}
}
