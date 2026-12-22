package ca.savoini.nicolas.velocityengine.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class InboundRequestLogTest {

	@Test
	void completeRecordsResponseAndComputesDuration() {

		InboundRequestLog inboundRequestLog = InboundRequestLog.builder()
				.traceId("trace-1")
				.spanId("span-1")
				.httpMethod("POST")
				.urlPath("/api/file/file-import")
				.receivedAt(Instant.parse("2026-01-01T10:00:00.000Z"))
				.build();

		inboundRequestLog.complete((short) 200, "{}", Instant.parse("2026-01-01T10:00:00.250Z"));

		assertThat(inboundRequestLog.getResponseStatus()).isEqualTo((short) 200);
		assertThat(inboundRequestLog.getResponseBody()).isEqualTo("{}");
		assertThat(inboundRequestLog.getCompletedAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00.250Z"));
		assertThat(inboundRequestLog.getDurationMs()).isEqualTo(250L);
	}
}
