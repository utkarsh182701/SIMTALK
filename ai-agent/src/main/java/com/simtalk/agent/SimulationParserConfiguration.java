package com.simtalk.agent;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.simtalk.agent.parser.LlmSimulationParser;
import com.simtalk.agent.parser.MockSimulationParser;
import com.simtalk.agent.parser.SimulationParser;

@Configuration(proxyBeanMethods = false)
public class SimulationParserConfiguration {

    @Bean
    SimulationParser simulationParser() {
        return createParser(System.getenv());
    }

    static SimulationParser createParser(Map<String, String> env) {
        var fallback = new MockSimulationParser();
        if (!Boolean.parseBoolean(env.get("SIMTALK_LLM_ENABLED"))) {
            return fallback;
        }
        String baseUrl = env.getOrDefault("SIMTALK_LLM_BASE_URL", "https://api.openai.com/v1");
        URI endpoint = validateBaseUrl(baseUrl);
        // Never forward an existing OpenAI credential when the user selects Groq.
        String keyName = "api.groq.com".equalsIgnoreCase(endpoint.getHost()) ? "GROQ_API_KEY" : "OPENAI_API_KEY";
        String key = env.getOrDefault(keyName, "").strip();
        String model = env.getOrDefault("SIMTALK_LLM_MODEL", "").strip();
        if (key.isEmpty() || model.isEmpty()) {
            return fallback;
        }

        var options = OpenAiChatOptions.builder()
                .baseUrl(baseUrl)
                .apiKey(key)
                .model(model)
                .timeout(Duration.ofSeconds(30))
                .maxRetries(0)
                .build();
        return new LlmSimulationParser(OpenAiChatModel.builder().options(options).build(), fallback);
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
