package com.simtalk.agent.diagnosis;

import java.util.List;

/** The source identifies who prioritized actions. Classification is always local. */
public record DiagnosisReport(List<Finding> findings, Source source, List<String> retrievedDocuments) {
    public enum Source { RULES, GROQ, RULES_FALLBACK }
    public enum ErrorType {
        MESH_ERROR, MISSING_CONFIGURATION, BOUNDARY_CONDITION,
        SOLVER_DIVERGENCE, NUMERICAL_INSTABILITY, UNKNOWN_FATAL
    }
    public enum Severity { WARNING, ERROR, CRITICAL }

    public DiagnosisReport {
        findings = List.copyOf(findings);
        retrievedDocuments = List.copyOf(retrievedDocuments);
    }

    public record Finding(ErrorType type, Severity severity, int lineNumber,
                          String summary, List<CorrectiveAction> actions) {
        public Finding {
            actions = List.copyOf(actions);
        }

        /** Critical failures require a human to establish a safe recovery path. */
        public boolean isRecoverable() {
            return severity != Severity.CRITICAL;
        }
    }
}
