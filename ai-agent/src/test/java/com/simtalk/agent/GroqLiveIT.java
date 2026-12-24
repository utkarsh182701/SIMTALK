package com.simtalk.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.simtalk.agent.model.SimulationRequest;
import com.simtalk.agent.model.SimulationResponse;
import com.simtalk.agent.parser.LlmSimulationParser;

import static org.junit.jupiter.api.Assertions.*;

/** Outside Surefire's default test names. Opt in only with a confirmed Groq Free Plan key. */
@EnabledIfSystemProperty(named = "simtalk.groq.live", matches = "true")
class GroqLiveIT {
    private static final String MODEL = "openai/gpt-oss-20b";
    private static final String BASE_URL = "https://api.groq.com/openai/v1";

    @Test
    void extractsPipeFlowUsingGroq() {
        var env = System.getenv();
        assertTrue(BASE_URL.equals(env.get("SIMTALK_LLM_BASE_URL")), "Set the Groq base URL");
        assertTrue(MODEL.equals(env.get("SIMTALK_LLM_MODEL")), "Set the documented Groq model");
        assertTrue(Boolean.parseBoolean(env.get("SIMTALK_LLM_ENABLED")), "Enable the LLM parser");
        assertFalse(env.getOrDefault("GROQ_API_KEY", "").isBlank(), "Set GROQ_API_KEY");

        var parser = SimulationParserConfiguration.createParser(env);
        assertInstanceOf(LlmSimulationParser.class, parser, "Mock parser selected before the request");
        var response = parser.parse(new SimulationRequest(
                "Simulate water flowing through a 2 metre pipe with a diameter of 10 mm at 5 cm/s."));

        assertEquals(SimulationResponse.Source.LLM, response.source(), "Groq failed. Mock fallback cannot pass.");
        assertTrue(response.isSupported(), "Groq returned incomplete, invalid or unsupported parameters");
        var values = response.extractedParameters();
        assertEquals("water", values.fluid());
        assertEquals(2.0, values.lengthM(), 1e-9);
        assertEquals(0.01, values.diameterM(), 1e-9);
        assertEquals(0.05, values.inletVelocityMps(), 1e-9);
        assertEquals(500.0, response.reynoldsNumber(), 1e-6);
        System.out.printf("Source: Groq LLM (%s). Length %s m, diameter %s m, velocity %s m/s. Java Re = %.2f%n",
                MODEL, values.lengthM(), values.diameterM(), values.inletVelocityMps(), response.reynoldsNumber());
    }
}
