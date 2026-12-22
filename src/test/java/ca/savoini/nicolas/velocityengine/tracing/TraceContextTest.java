package ca.savoini.nicolas.velocityengine.tracing;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraceContextTest {

	@AfterEach
	void clearMdc() {

		MDC.clear();
	}

	@Test
	void currentTraceIdReturnsTheValueFromTheMdc() {

		MDC.put(TraceContext.TRACE_ID_KEY, "trace-1");

		assertThat(TraceContext.currentTraceId()).isEqualTo("trace-1");
	}

	@Test
	void currentSpanIdReturnsTheValueFromTheMdc() {

		MDC.put(TraceContext.SPAN_ID_KEY, "span-1");

		assertThat(TraceContext.currentSpanId()).isEqualTo("span-1");
	}

	@Test
	void currentTraceIdFailsWhenMissing() {

		assertThatThrownBy(TraceContext::currentTraceId)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(TraceContext.TRACE_ID_KEY);
	}

	@Test
	void currentSpanIdFailsWhenMissing() {

		assertThatThrownBy(TraceContext::currentSpanId)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(TraceContext.SPAN_ID_KEY);
	}
}
