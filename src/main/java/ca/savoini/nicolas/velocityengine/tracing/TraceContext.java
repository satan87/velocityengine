package ca.savoini.nicolas.velocityengine.tracing;

import org.slf4j.MDC;

/**
 * Names and accessors for the tracing values of the current request.
 * <ul>
 *   <li>trace id: shared across applications, received in the {@code trace_id} header or generated;</li>
 *   <li>span id: specific to this application and this request, always generated.</li>
 * </ul>
 * Values are held in the logging MDC by {@link TracingFilter} for the duration of the request.
 */
public final class TraceContext {

	public static final String TRACE_ID_HEADER = "trace_id";
	public static final String SPAN_ID_HEADER = "span_id";
	public static final String TRACE_ID_KEY = "traceId";
	public static final String SPAN_ID_KEY = "spanId";

	private TraceContext() {
	}

	public static String currentTraceId() {

		return required(TRACE_ID_KEY);
	}

	public static String currentSpanId() {

		return required(SPAN_ID_KEY);
	}

	private static String required(String key) {

		String value = MDC.get(key);
		if (value == null) {
			throw new IllegalStateException("No " + key + " in the current context; is the request going through TracingFilter?");
		}
		return value;
	}
}
