package ca.savoini.nicolas.velocityengine.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * Decision for one load attempt, serialized as
 * {@code {"id":"1234","customer_id":"1234","accepted":true}}.
 * The property order is fixed so output lines match the expected format exactly.
 *
 * @param id         load identifier from the request
 * @param customerId external customer identifier from the request
 * @param accepted   whether the load was accepted
 */
@JsonPropertyOrder({"id", "customer_id", "accepted"})
public record LoadResponse(
		@JsonProperty("id") String id,
		@JsonProperty("customer_id") String customerId,
		@JsonProperty("accepted") boolean accepted) {
}
