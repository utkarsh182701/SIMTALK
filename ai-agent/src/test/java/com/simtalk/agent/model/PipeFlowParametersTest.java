package com.simtalk.agent.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PipeFlowParametersTest {

    @Test
    void normalizesFluidNameAndPreservesSiInputs() {
        var pipe = new PipeFlowParameters(" Water ", 2.0, 0.01, 0.05);

        assertEquals("water", pipe.fluid());
        assertEquals(2.0, pipe.lengthM());
        assertEquals(0.01, pipe.diameterM());
        assertEquals(0.05, pipe.inletVelocityMps());
    }

    @ParameterizedTest
    @CsvSource({
            "2.0, 0.01, 0.05, 500",
            "4.0, 0.01, 0.05, 500",
            "2.0, 0.02, 0.05, 1000",
            "2.0, 0.01, 0.50, 5000"
    })
    void calculatesReynoldsNumberFromDiameterAndMeanVelocity(
            double lengthM, double diameterM, double velocityMps, double expected) {
        var pipe = new PipeFlowParameters("water", lengthM, diameterM, velocityMps);

        assertEquals(expected, pipe.reynoldsNumber(), 1e-9);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "air", "oil"})
    void rejectsMissingOrUnsupportedFluid(String fluid) {
        assertThrows(IllegalArgumentException.class,
                () -> new PipeFlowParameters(fluid, 2.0, 0.01, 0.05));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidValuesInEachNumericField(double invalid) {
        assertThrows(IllegalArgumentException.class,
                () -> new PipeFlowParameters("water", invalid, 0.01, 0.05));
        assertThrows(IllegalArgumentException.class,
                () -> new PipeFlowParameters("water", 2.0, invalid, 0.05));
        assertThrows(IllegalArgumentException.class,
                () -> new PipeFlowParameters("water", 2.0, 0.01, invalid));
    }

    @Test
    void rejectsReynoldsNumberOverflow() {
        var pipe = new PipeFlowParameters("water", 2.0, 0.01, Double.MAX_VALUE);

        assertThrows(IllegalArgumentException.class, pipe::reynoldsNumber);
    }
}
