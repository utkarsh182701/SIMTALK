package com.simtalk.agent.model;

import org.jspecify.annotations.Nullable;

/**
 * Unvalidated pipe inputs in SI units. A null field means the parser found no value.
 * Boxed numbers keep a missing measurement distinct from an invalid zero.
 */
public record ExtractedParameters(
        @Nullable String fluid,
        @Nullable Double lengthM,
        @Nullable Double diameterM,
        @Nullable Double inletVelocityMps) {
}
