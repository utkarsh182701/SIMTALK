package com.simtalk.agent;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import tools.jackson.databind.json.JsonMapper;

import com.simtalk.agent.diagnosis.DiagnosisReport;
import com.simtalk.agent.model.SimulationRequest;
import com.simtalk.agent.model.SimulationResponse;
import com.simtalk.agent.parser.LlmSimulationParser;
import com.simtalk.agent.parser.MockSimulationParser;
import com.simtalk.agent.rag.LocalKnowledgeBase;

import static org.junit.jupiter.api.Assertions.*;

class SimulationParserConfigurationTest {
    @Test
    void diagnosisOnlyUsesTheConfiguredGroqEndpoint() {
        ChatModel unavailable = prompt -> {
            throw new IllegalStateException("Simulated provider failure");
        };
        String log = "Failed 2 mesh checks.";
        var groq = Map.of("SIMTALK_LLM_BASE_URL", "https://api.groq.com/openai/v1");
        assertEquals(DiagnosisReport.Source.RULES,
                SimulationParserConfiguration.diagnoserFor(Map.of(), unavailable).diagnose(log).source());
        assertEquals(DiagnosisReport.Source.RULES,
                SimulationParserConfiguration.diagnoserFor(groq, null).diagnose(log).source());
        assertEquals(DiagnosisReport.Source.RULES_FALLBACK,
                SimulationParserConfiguration.diagnoserFor(groq, unavailable).diagnose(log).source());
    }

    @Test
    void groqRequiresItsOwnKeyWithoutMakingAnyRequest() {
        var config = new java.util.HashMap<>(Map.of(
                "SIMTALK_LLM_ENABLED", "true",
                "SIMTALK_LLM_MODEL", "openai/gpt-oss-20b",
                "SIMTALK_LLM_BASE_URL", "https://api.groq.com/openai/v1",
                "OPENAI_API_KEY", UUID.randomUUID().toString()));
        assertInstanceOf(MockSimulationParser.class, SimulationParserConfiguration.createParser(config));
        config.remove("OPENAI_API_KEY");
        config.put("GROQ_API_KEY", UUID.randomUUID().toString());
        assertInstanceOf(LlmSimulationParser.class, SimulationParserConfiguration.createParser(config));
    }

    @Test
    void requiresOptInAndConfiguration() {
        assertInstanceOf(MockSimulationParser.class, SimulationParserConfiguration.createParser(Map.of(
                "OPENAI_API_KEY", UUID.randomUUID().toString(), "SIMTALK_LLM_MODEL", "test-model")));
        assertInstanceOf(MockSimulationParser.class, SimulationParserConfiguration.createParser(Map.of(
                "SIMTALK_LLM_ENABLED", "true", "SIMTALK_LLM_MODEL", "test-model")));
        assertInstanceOf(MockSimulationParser.class, SimulationParserConfiguration.createParser(Map.of(
                "SIMTALK_LLM_ENABLED", "true", "OPENAI_API_KEY", UUID.randomUUID().toString())));
    }

    @Test
    void refusesPlainHttpToRemoteProviders() {
        assertThrows(IllegalArgumentException.class, () -> SimulationParserConfiguration.createParser(Map.of(
                "SIMTALK_LLM_ENABLED", "true",
                "OPENAI_API_KEY", UUID.randomUUID().toString(),
                "SIMTALK_LLM_MODEL", "test-model",
                "SIMTALK_LLM_BASE_URL", "http://example.invalid/v1")));
    }

    @Test
    void sendsConfiguredModelAndAuthorizationToLocalChatCompletionsServer() throws Exception {
        var mapper = JsonMapper.builder().build();
        String token = UUID.randomUUID().toString();
        var body = new AtomicReference<String>();
        var authorization = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                String content = """
                        {"kind":"PIPE_FLOW","parameters":{
                          "fluid":"water","lengthM":2,"diameterM":0.01,"inletVelocityMps":0.05
                        }}
                        """;
                byte[] response = """
                        {"id":"local","object":"chat.completion","created":1,"model":"test-model",
                         "choices":[{"index":0,"finish_reason":"stop",
                           "message":{"role":"assistant","content":%s}}]}
                        """.formatted(mapper.writeValueAsString(content)).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            var parser = SimulationParserConfiguration.createParser(Map.of(
                    "SIMTALK_LLM_ENABLED", "true",
                    "OPENAI_API_KEY", token,
                    "SIMTALK_LLM_MODEL", "test-model",
                    "SIMTALK_LLM_BASE_URL", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1"));
            assertInstanceOf(LlmSimulationParser.class, parser);
            var request = new SimulationRequest(
                    "Pump water at five centimetres per second through a two metre pipe of one cm diameter.");
            var result = parser.parse(request);

            assertEquals("Bearer " + token, authorization.get());
            var payload = mapper.readTree(body.get());
            assertEquals("test-model", payload.get("model").asString());
            assertEquals(request.prompt(), payload.get("messages").get(1).get("content").asString());
            var system = payload.get("messages").get(0);
            assertEquals("system", system.get("role").asString());
            String instructions = system.get("content").asString();
            assertTrue(result.retrievedDocuments().contains("si-units.md"));
            assertTrue(result.retrievedDocuments().contains("pipe-flow.md"));
            var expected = LocalKnowledgeBase.retrieve(request.prompt());
            assertEquals(expected.stream().map(LocalKnowledgeBase.Document::filename).toList(),
                    result.retrievedDocuments());
            for (var document : expected) {
                assertTrue(instructions.contains("[" + document.filename() + "]\n" + document.text()));
            }
            assertFalse(instructions.contains("checkMesh"));
            assertFalse(instructions.contains("https://doc.openfoam.com"));
            assertFalse(body.get().contains(token));
            assertEquals(SimulationResponse.Source.LLM, result.source());
            assertTrue(result.isSupported(), result::toString);
            assertEquals(500, result.reynoldsNumber(), 1e-9);
        } finally {
            server.stop(0);
        }
    }
}
