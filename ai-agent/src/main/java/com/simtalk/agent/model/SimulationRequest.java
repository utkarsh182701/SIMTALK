package com.simtalk.agent.model;

/** A natural-language description of the requested simulation. */
public record SimulationRequest(String prompt) {
    public SimulationRequest {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("prompt is required");
        }
        prompt = prompt.strip();
    }
}
