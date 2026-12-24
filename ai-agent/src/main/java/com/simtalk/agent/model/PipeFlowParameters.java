package com.simtalk.agent.model;

/**
 * Inputs for steady flow through a circular pipe. Convert to SI units before construction.
 *
 * @param fluid supported fluid name, currently water
 * @param lengthM pipe length in metres
 * @param diameterM internal pipe diameter in metres
 * @param inletVelocityMps mean inlet velocity in metres per second
 */
public record PipeFlowParameters(
        String fluid,
        double lengthM,
        double diameterM,
        double inletVelocityMps) {

    // Constant water properties for the SimTalk benchmark, in m²/s.
    private static final double WATER_KINEMATIC_VISCOSITY = 1.0e-6;

    public PipeFlowParameters {
        fluid = normalizeFluid(fluid);
        requirePositiveFinite("lengthM", lengthM);
        requirePositiveFinite("diameterM", diameterM);
        requirePositiveFinite("inletVelocityMps", inletVelocityMps);
    }

    static String normalizeFluid(String fluid) {
        if (fluid == null || fluid.isBlank()) {
            throw new IllegalArgumentException("fluid is required");
        }
        if (!"water".equalsIgnoreCase(fluid.strip())) {
            throw new IllegalArgumentException("Only water is supported");
        }
        return "water";
    }

    /** Returns the dimensionless Reynolds number Re = V D / ν. */
    public double reynoldsNumber() {
        double result = inletVelocityMps * diameterM / WATER_KINEMATIC_VISCOSITY;
        requirePositiveFinite("Reynolds number", result);
        return result;
    }

    static void requirePositiveFinite(String name, double value) {
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException(name + " must be finite and greater than zero");
        }
    }
}
