package com.simtalk.agent.parser;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.converter.BeanOutputConverter;

import com.simtalk.agent.model.ExtractedParameters;
import com.simtalk.agent.model.SimulationRequest;
import com.simtalk.agent.model.SimulationResponse;

import static org.junit.jupiter.api.Assertions.*;

class LlmSimulationParserTest {
    private static final SimulationRequest REQUEST = new SimulationRequest(
            "Simulate water through a 2 m pipe of diameter 10 mm at 0.05 m/s");

    private SimulationResponse parseReply(String json) {
        ChatModel model = prompt -> {
            assertEquals(REQUEST.prompt(), prompt.getUserMessage().getText());
            assertTrue(prompt.getSystemMessage().getText().contains("inletVelocityMps"));
            return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        };
        return new LlmSimulationParser(model, request -> fail("Unexpected fallback")).parse(REQUEST);
    }

    @Test
    void modelSchemaAllowsMissingMeasurements() {
        var schema = new BeanOutputConverter<>(ExtractedParameters.class).getJsonSchemaMap();
        assertEquals(List.of(), schema.getOrDefault("required", List.of()));
    }

    @Test
    void computesReynoldsNumberLocallyEvenIfModelAddsItsOwnAnswer() {
        var result = parseReply("""
                {"kind":"PIPE_FLOW","parameters":{
                  "fluid":"water","lengthM":2,"diameterM":0.01,"inletVelocityMps":0.05
                },"reynoldsNumber":12,"retrievedDocuments":["fabricated.md"]}
                """);

        assertTrue(result.isSupported());
        assertTrue(result.retrievedDocuments().contains("pipe-flow.md"));
        assertFalse(result.retrievedDocuments().contains("fabricated.md"));
        assertThrows(UnsupportedOperationException.class, () -> result.retrievedDocuments().clear());
        assertEquals(new ExtractedParameters("water", 2.0, 0.01, 0.05), result.extractedParameters());
        assertEquals(500, result.reynoldsNumber(), 1e-9);
    }

    @Test
    void keepsPartialResultsAndReportsBothNullAndAbsentMeasurements() {
        var result = parseReply("""
                {"kind":"PIPE_FLOW","parameters":{"fluid":"water","lengthM":2,"diameterM":null}}
                """);

        assertFalse(result.isSupported());
        assertEquals(List.of("diameterM", "inletVelocityMps"), result.missingParameters());
        assertEquals(2.0, result.extractedParameters().lengthM());
        assertTrue(result.validationErrors().isEmpty());
        assertNull(result.reynoldsNumber());
    }

    @Test
    void rejectsNonWaterAndInvalidMeasurementsTogether() {
        var result = parseReply("""
                {"kind":"PIPE_FLOW","parameters":{"fluid":"oil","lengthM":-1,"diameterM":0.01}}
                """);

        assertFalse(result.isSupported());
        assertTrue(result.validationErrors().contains("Only water is supported"));
        assertTrue(result.validationErrors().stream().anyMatch(error -> error.contains("lengthM")));
        assertEquals(List.of("inletVelocityMps"), result.missingParameters());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.2, 0.5})
    void modelCannotOverrideReynoldsLimit(double speed) {
        var result = parseReply("""
                {"kind":"PIPE_FLOW","parameters":{
                  "fluid":"water","lengthM":2,"diameterM":0.01,"inletVelocityMps":%s
                },"supported":true}
                """.formatted(speed));

        assertFalse(result.isSupported());
        assertEquals(10000 * speed, result.reynoldsNumber(), 1e-9);
        assertTrue(result.validationErrors().stream().anyMatch(error -> error.contains("2000")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OTHER_REQUEST", "UNSUPPORTED_FLOW", "AMBIGUOUS"})
    void unsupportedIntentOverridesOtherwiseValidNumbers(String kind) {
        var result = parseReply("""
                {"kind":"%s","parameters":{
                  "fluid":"water","lengthM":2,"diameterM":0.01,"inletVelocityMps":0.05
                }}
                """.formatted(kind));

        assertFalse(result.isSupported());
        assertFalse(result.validationErrors().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not JSON", "null", "{}", "{\"kind\":\"PIPE_FLOW\"}", "{\"kind\":\"UNKNOWN\"}"})
    void invalidRepliesDoNotBecomeApprovedSimulations(String reply) {
        var result = parseReply(reply);

        assertFalse(result.retrievedDocuments().isEmpty());
        assertFalse(result.isSupported());
        assertFalse(result.validationErrors().isEmpty());
        assertNull(result.reynoldsNumber());
    }

    @Test
    void contextDoesNotLeakBetweenRequestsOrSupplyMissingValues() {
        ChatModel model = prompt -> {
            String instructions = prompt.getSystemMessage().getText();
            if (prompt.getUserMessage().getText().contains("Reynolds")) {
                assertTrue(instructions.contains("[reynolds-number.md]"));
                return new ChatResponse(List.of(new Generation(new AssistantMessage("""
                        {"kind":"PIPE_FLOW","parameters":{"fluid":"water"}}
                        """))));
            }
            assertFalse(instructions.contains("Scientific background"));
            return new ChatResponse(List.of(new Generation(new AssistantMessage("""
                    {"kind":"OTHER_REQUEST","parameters":{}}
                    """))));
        };
        var parser = new LlmSimulationParser(model, request -> fail("Unexpected fallback"));
        var partial = parser.parse(new SimulationRequest("Water pipe flow with low Reynolds number"));
        assertEquals(List.of("lengthM", "diameterM", "inletVelocityMps"), partial.missingParameters());
        assertFalse(partial.isSupported());
        assertTrue(partial.retrievedDocuments().contains("reynolds-number.md"));

        var unrelated = parser.parse(new SimulationRequest("Write a poem about rabbits"));
        assertTrue(unrelated.retrievedDocuments().isEmpty());
        assertFalse(unrelated.isSupported());
    }

    @Test
    void providerFailureUsesLocalParser() {
        ChatModel unavailable = prompt -> {
            throw new IllegalStateException("Provider unavailable");
        };
        var fallback = new MockSimulationParser();
        var parser = new LlmSimulationParser(unavailable, fallback);

        var request = new SimulationRequest(
                "Simulate water flowing through a 2 metre pipe with a diameter of 10 mm at 5 cm/s.");
        var result = parser.parse(request);
        var local = fallback.parse(request);
        assertTrue(local.retrievedDocuments().isEmpty());
        assertTrue(result.retrievedDocuments().contains("si-units.md"));
        assertEquals(local.withRetrievedDocuments(result.retrievedDocuments()), result);
        assertEquals(500.0, result.reynoldsNumber(), 1e-6);
        assertEquals(SimulationResponse.Source.MOCK, result.source());
    }
}
