package com.simtalk.agent.diagnosis;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import com.simtalk.agent.diagnosis.DiagnosisReport.Source;

import static com.simtalk.agent.diagnosis.CorrectiveAction.*;
import static org.junit.jupiter.api.Assertions.*;

class GroqDiagnosisTest {
    private static final String MESH_LOG = "Failed 1 mesh checks.";

    private static ChatResponse reply(String json) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
    }

    @Test
    void modelReceivesRetrievedContextAndFixedSymptomsWithoutRawLogContent() {
        var diagnoser = new OpenFoamLogDiagnoser(prompt -> {
            assertTrue(prompt.getSystemMessage().getText().contains("[case-files.md]"));
            assertTrue(prompt.getSystemMessage().getText().contains("controlDict"));
            assertTrue(prompt.getUserMessage().getText().contains("VERIFY_CASE_LAYOUT"));
            assertFalse(prompt.getContents().contains("private-marker"));
            assertFalse(prompt.getUserMessage().getText().contains("UNKNOWN_FATAL"));
            return reply("""
                    {"MISSING_CONFIGURATION":["RESTORE_CONFIGURATION","VERIFY_CASE_LAYOUT"],
                     "BOUNDARY_CONDITION":["REVIEW_PATCH_TYPES"]}
                    """);
        });
        var report = diagnoser.diagnose("""
                cannot find file "/case/private-marker/system/controlDict"
                Cannot find patchField entry for outlet
                Segmentation fault
                """);
        assertEquals(Source.GROQ, report.source());
        assertEquals(3, report.findings().size());
        assertEquals(List.of(REQUEST_MANUAL_REVIEW), report.findings().getFirst().actions());
        assertEquals(List.of(RESTORE_CONFIGURATION, VERIFY_CASE_LAYOUT), report.findings().get(1).actions());
        assertEquals(List.of(REVIEW_PATCH_TYPES), report.findings().getLast().actions());
        assertFalse(report.toString().contains("private-marker"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invalid JSON", "null", "{}", "{\"MESH_ERROR\":[]}",
            "{\"MESH_ERROR\":[\"REVIEW_PATCH_TYPES\"]}",
            "{\"MESH_ERROR\":[\"REVIEW_MESH_QUALITY\",\"REVIEW_MESH_QUALITY\"]}",
            "{\"MESH_ERROR\":[\"REVIEW_MESH_QUALITY\"],\"command\":\"arbitrary text\"}",
            "{\"MESH_ERROR\":[\"run something\"]}",
            "{\"MESH_ERROR\":[\"CHECK_BLOCK_GEOMETRY\"],\"MESH_ERROR\":[\"REVIEW_MESH_QUALITY\"]}",
            "{\"MESH_ERROR\":[\"REVIEW_MESH_QUALITY\"]} {}",
            "{\"MESH_ERROR\":[\"REVIEW_MESH_QUALITY\"],\"severity\":\"WARNING\"}"
    })
    void invalidOrDisallowedAdviceFallsBackToTheEntireRuleSet(String answer) {
        var report = new OpenFoamLogDiagnoser(prompt -> reply(answer)).diagnose(MESH_LOG);
        var local = new OpenFoamLogDiagnoser().diagnose(MESH_LOG);
        assertEquals(Source.RULES_FALLBACK, report.source());
        assertEquals(local.findings(), report.findings());
        assertEquals(local.retrievedDocuments(), report.retrievedDocuments());
    }

    @Test
    void providerFailureRetainsLocalRecommendations() {
        var report = new OpenFoamLogDiagnoser(prompt -> {
            throw new IllegalStateException("Provider unavailable");
        }).diagnose(MESH_LOG);
        assertEquals(Source.RULES_FALLBACK, report.source());
        assertEquals(List.of(REVIEW_MESH_QUALITY, CHECK_BLOCK_GEOMETRY), report.findings().getFirst().actions());
    }
}
