package com.simtalk.agent.parser;

import com.simtalk.agent.model.SimulationRequest;
import com.simtalk.agent.model.SimulationResponse;

@FunctionalInterface
public interface SimulationParser {
    SimulationResponse parse(SimulationRequest request);
}
