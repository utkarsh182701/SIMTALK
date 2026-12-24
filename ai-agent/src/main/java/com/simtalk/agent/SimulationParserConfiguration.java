package com.simtalk.agent;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.simtalk.agent.diagnosis.OpenFoamLogDiagnoser;
import com.simtalk.agent.parser.LlmSimulationParser;
import com.simtalk.agent.parser.MockSimulationParser;
import com.simtalk.agent.parser.SimulationParser;

@Configuration(proxyBeanMethods = false)
public class SimulationParserConfiguration {
    private final @Nullable ChatModel model = createModel(System.getenv());

    @Bean
    SimulationParser simulationParser() {
        return parserFor(model);
    }

    @Bean
    OpenFoamLogDiagnoser openFoamLogDiagnoser() {
        return diagnoserFor(System.getenv(), model);
    }

    static OpenFoamLogDiagnoser diagnoserFor(Map<String, String> env, @Nullable ChatModel model) {
        boolean groq = "https://api.groq.com/openai/v1".equals(env.get("SIMTALK_LLM_BASE_URL"));
        return new OpenFoamLogDiagnoser(groq ? model : null);
    }

    static SimulationParser createParser(Map<String, String> env) {
        return parserFor(createModel(env));
    }

    private static SimulationParser parserFor(@Nullable ChatModel model) {
        var fallback = new MockSimulationParser();
        return model == null ? fallback : new LlmSimulationParser(model, fallback);
    }

    private static @Nullable ChatModel createModel(Map<String, String> env) {
        if (!Boolean.parseBoolean(env.get("SIMTALK_LLM_ENABLED"))) {
            return null;
        }
        String baseUrl = env.getOrDefault("SIMTALK_LLM_BASE_URL", "https://api.openai.com/v1");
        URI endpoint = validateBaseUrl(baseUrl);
        // Never forward an existing OpenAI credential when the user selects Groq.
        String keyName = "api.groq.com".equalsIgnoreCase(endpoint.getHost()) ? "GROQ_API_KEY" : "OPENAI_API_KEY";
        String key = env.getOrDefault(keyName, "").strip();
        String model = env.getOrDefault("SIMTALK_LLM_MODEL", "").strip();
        if (key.isEmpty() || model.isEmpty()) {
            return null;
        }

        var options = OpenAiChatOptions.builder()
                .baseUrl(baseUrl)
                .apiKey(key)
                .model(model)
                .timeout(Duration.ofSeconds(30))
                .maxRetries(0)
                .build();
        return OpenAiChatModel.builder().options(options).build();
    }

    private static URI validateBaseUrl(String baseUrl) {
        URI uri = URI.create(baseUrl);
        boolean localHttp = "http".equals(uri.getScheme()) && uri.getHost() != null
                && Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null || (!"https".equals(uri.getScheme()) && !localHttp)) {
            throw new IllegalArgumentException("SIMTALK_LLM_BASE_URL must use HTTPS or local HTTP without credentials");
        }
        return uri;
    }
}
