package com.simtalk.agent.model;

/**
 * Unvalidated pipe inputs in SI units. A null field means the parser found no value.
 * Boxed numbers keep a missing measurement distinct from an invalid zero.
 */
public record ExtractedParameters(
        String fluid,
        Double lengthM,
        Double diameterM,
        Double inletVelocityMps) {
}
