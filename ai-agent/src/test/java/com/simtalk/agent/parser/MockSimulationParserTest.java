package com.simtalk.agent.parser;

import java.util.List;

import com.simtalk.agent.model.ExtractedParameters;
import com.simtalk.agent.model.SimulationRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class MockSimulationParserTest {
    private final SimulationParser parser = new MockSimulationParser();

    @ParameterizedTest
    @ValueSource(strings = {
            "Simulate water through a 2 m pipe with a diameter of 10 mm at 0.05 m/s.",
            "WATER at 5 cm/s, diameter: 1 cm, length = 200 cm.",
            "Water in a 2-metre-long pipe, 10 millimetres in diameter at 0.05 metres per second.",
            "Water in a 2m long, 0.01m diameter pipe at 5e-2m/s"
    })
    void parsesEquivalentMetricPrompts(String prompt) {
        var result = parser.parse(new SimulationRequest(prompt));

        assertTrue(result.isSupported());
        assertEquals(new ExtractedParameters("water", 2.0, 0.01, 0.05), result.extractedParameters());
        assertEquals(500, result.reynoldsNumber(), 1e-9);
        assertTrue(result.missingParameters().isEmpty());
        assertTrue(result.validationErrors().isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsEmptyPrompt(String prompt) {
        assertThrows(IllegalArgumentException.class, () -> new SimulationRequest(prompt));
    }

    @Test
    void preservesPartialDataWithoutAssumingWaterOrAPipeLength() {
        var result = parser.parse(new SimulationRequest("10 mm diameter at 0.1 m/s"));

        assertFalse(result.isSupported());
        assertEquals(new ExtractedParameters(null, null, 0.01, 0.1), result.extractedParameters());
        assertEquals(List.of("fluid", "lengthM"), result.missingParameters());
        assertTrue(result.validationErrors().isEmpty());
        assertNull(result.reynoldsNumber());
    }

    @Test
    void reportsMissingMeasurementsWithoutInventingDefaults() {
        var result = parser.parse(new SimulationRequest("Simulate water flowing through a pipe"));

        assertFalse(result.isSupported());
        assertEquals(List.of("lengthM", "diameterM", "inletVelocityMps"), result.missingParameters());
    }

    @Test
    void distinguishesInvalidNumbersFromMissingMeasurements() {
        var result = parser.parse(new SimulationRequest("Water in a pipe of diameter -1 cm at 0 m/s"));

        assertFalse(result.isSupported());
        assertEquals(List.of("lengthM"), result.missingParameters());
        assertTrue(result.validationErrors().stream().anyMatch(error -> error.contains("diameterM")));
        assertTrue(result.validationErrors().stream().anyMatch(error -> error.contains("inletVelocityMps")));
        assertNull(result.reynoldsNumber());
    }

    @ParameterizedTest
    @ValueSource(strings = {"air", "oil", "fluid: acetone"})
    void rejectsUnsupportedFluidWithoutUsingWaterProperties(String fluid) {
        var result = parser.parse(new SimulationRequest(fluid + " in a 2 m pipe, diameter 10 mm at 0.05 m/s"));

        assertFalse(result.isSupported());
        assertTrue(result.missingParameters().isEmpty());
        assertTrue(result.validationErrors().contains("Only water is supported"));
        assertNull(result.reynoldsNumber());
    }

    @Test
    void acceptsFlowJustBelowLimit() {
        var result = parser.parse(new SimulationRequest("Water, length 2 m, diameter 10 mm at 0.1999 m/s"));

        assertTrue(result.isSupported());
        assertEquals(1999, result.reynoldsNumber(), 1e-9);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.2, 0.5})
    void rejectsFlowAtAndAboveLimitButKeepsReynoldsNumber(double speed) {
        var result = parser.parse(new SimulationRequest(
                "Water in a 2 m pipe with 10 mm diameter at " + speed + " m/s"));

        assertFalse(result.isSupported());
        assertEquals(speed * 10000, result.reynoldsNumber(), 1e-9);
        assertTrue(result.validationErrors().stream().anyMatch(error -> error.contains("2000")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Turbulent water in a 2 m pipe with diameter 1 cm at 0.05 m/s",
            "Water and oil in a 2 m pipe with diameter 1 cm at 0.05 m/s",
            "Water, length 2 m, diameter 1 cm, diameter 2 cm at 0.05 m/s"
    })
    void rejectsContradictoryOrUnsupportedInstructions(String prompt) {
        var result = parser.parse(new SimulationRequest(prompt));

        assertFalse(result.isSupported());
        assertFalse(result.validationErrors().isEmpty());
    }
}
