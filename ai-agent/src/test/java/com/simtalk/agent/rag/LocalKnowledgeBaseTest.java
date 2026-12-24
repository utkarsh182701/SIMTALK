package com.simtalk.agent.rag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class LocalKnowledgeBaseTest {
    @ParameterizedTest
    @CsvSource({
            "pipe flow velocity profile and pressure drop, pipe-flow.md",
            "Reynolds number and turbulent transition, reynolds-number.md",
            "convert 10mm and 5 cm/s to SI units, si-units.md",
            "OpenFOAM solver simpleFoam versus icoFoam, openfoam-solvers.md",
            "boundary conditions at inlet outlet wall noSlip, boundary-conditions.md",
            "checkMesh errors divergence residuals, simulation-errors.md"
    })
    void ranksTheRelevantCitedNoteFirst(String query, String filename) throws IOException {
        var document = LocalKnowledgeBase.retrieve(query).getFirst();
        assertEquals(filename, document.filename());
        assertFalse(document.text().contains("https://"));
        try (var input = getClass().getResourceAsStream("/knowledge/" + filename)) {
            assertNotNull(input);
            String markdown = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(markdown.contains("## References"));
            assertTrue(markdown.contains("](https://"));
        }
    }

    @Test
    void returnsUpToThreeDistinctMatchesInStableOrder() {
        String query = "pipe flow diameter Reynolds number SI mm boundary conditions mesh errors simpleFoam";
        var matches = LocalKnowledgeBase.retrieve(query);
        assertEquals(3, matches.size());
        assertEquals(3, matches.stream().distinct().count());
        assertEquals(matches, LocalKnowledgeBase.retrieve(query + " REYNOLDS reynolds!"));
    }

    @Test
    void neverPadsWithUnrelatedDocuments() {
        assertEquals(List.of("si-units.md"), LocalKnowledgeBase.retrieve("CENTIMETERS")
                .stream().map(LocalKnowledgeBase.Document::filename).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123 !", "what is the capital of France", "https www edu"})
    void unrelatedQueriesReturnNoDocuments(String query) {
        assertTrue(LocalKnowledgeBase.retrieve(query).isEmpty());
    }
}
