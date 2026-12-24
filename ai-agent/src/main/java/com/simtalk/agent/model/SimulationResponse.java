package com.simtalk.agent.model;

import java.util.ArrayList;
import java.util.List;

/** Parsing result. A computed Reynolds number is retained even for high-speed flows. */
public record SimulationResponse(
        ExtractedParameters extractedParameters,
        List<String> missingParameters,
        List<String> validationErrors,
        Double reynoldsNumber,
        Source source,
        List<String> retrievedDocuments) {

    /** Identifies the parser that produced the values, independently of retrieval. */
    public enum Source { LLM, MOCK, VALIDATION_ONLY }

    private static final int REYNOLDS_LIMIT = 2000;

    public SimulationResponse {
        missingParameters = List.copyOf(missingParameters);
        validationErrors = List.copyOf(validationErrors);
        retrievedDocuments = List.copyOf(retrievedDocuments);
    }

    public SimulationResponse(ExtractedParameters values, List<String> missing, List<String> errors,
                              Double reynolds, Source source) {
        this(values, missing, errors, reynolds, source, List.of());
    }

    public SimulationResponse(ExtractedParameters values, List<String> missing, List<String> errors, Double reynolds) {
        this(values, missing, errors, reynolds, Source.VALIDATION_ONLY);
    }

    public SimulationResponse withRetrievedDocuments(List<String> filenames) {
        return new SimulationResponse(extractedParameters, missingParameters, validationErrors,
                reynoldsNumber, source, filenames);
    }

    public boolean isSupported() {
        return missingParameters.isEmpty() && validationErrors.isEmpty()
                && reynoldsNumber != null && reynoldsNumber > 0 && reynoldsNumber < REYNOLDS_LIMIT;
    }

    /** Apply the same physical checks to values from any parser. */
    public static SimulationResponse evaluate(ExtractedParameters values, List<String> extractionErrors) {
        return evaluate(values, extractionErrors, Source.VALIDATION_ONLY);
    }

    public static SimulationResponse evaluate(ExtractedParameters values, List<String> extractionErrors, Source source) {
        List<String> missing = new ArrayList<>();
        List<String> errors = new ArrayList<>(extractionErrors);

        if (values.fluid() == null || values.fluid().isBlank()) {
            missing.add("fluid");
        } else {
            try {
                PipeFlowParameters.normalizeFluid(values.fluid());
            } catch (IllegalArgumentException e) {
                errors.add(e.getMessage());
            }
        }
        checkNumber("lengthM", values.lengthM(), missing, errors);
        checkNumber("diameterM", values.diameterM(), missing, errors);
        checkNumber("inletVelocityMps", values.inletVelocityMps(), missing, errors);

        Double reynolds = null;
        if (missing.isEmpty() && errors.isEmpty()) {
            try {
                var pipe = new PipeFlowParameters(values.fluid(), values.lengthM(),
                        values.diameterM(), values.inletVelocityMps());
                reynolds = pipe.reynoldsNumber();
                if (reynolds >= REYNOLDS_LIMIT) {
                    errors.add("Only laminar flow with Reynolds number below " + REYNOLDS_LIMIT + " is supported");
                }
            } catch (IllegalArgumentException e) {
                errors.add(e.getMessage());
            }
        }
        return new SimulationResponse(values, missing, errors, reynolds, source);
    }

    private static void checkNumber(String name, Double value, List<String> missing, List<String> errors) {
        if (value == null) {
            missing.add(name);
            return;
        }
        try {
            PipeFlowParameters.requirePositiveFinite(name, value);
        } catch (IllegalArgumentException e) {
            errors.add(e.getMessage());
        }
    }
}
