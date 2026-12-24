package com.simtalk.agent.diagnosis;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.simtalk.agent.diagnosis.DiagnosisReport.ErrorType;
import com.simtalk.agent.diagnosis.DiagnosisReport.Severity;
import com.simtalk.agent.diagnosis.DiagnosisReport.Source;

import static com.simtalk.agent.diagnosis.CorrectiveAction.*;
import static com.simtalk.agent.diagnosis.DiagnosisReport.ErrorType.*;
import static org.junit.jupiter.api.Assertions.*;

class OpenFoamLogDiagnoserTest {
    private final OpenFoamLogDiagnoser local = new OpenFoamLogDiagnoser();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Failed 2 mesh checks. | MESH_ERROR | ERROR | simulation-errors.md",
            "Cannot find file /case/system/fvSchemes | MISSING_CONFIGURATION | ERROR | case-files.md",
            "Cannot find patchField entry for inlet | BOUNDARY_CONDITION | ERROR | boundary-conditions.md",
            "inconsistent patch and patchField types for wall | BOUNDARY_CONDITION | ERROR | boundary-conditions.md",
            "SIMPLE solution not converged within 1000 iterations | SOLVER_DIVERGENCE | WARNING | solver-stability.md",
            "GAMG: Solver diverged | SOLVER_DIVERGENCE | ERROR | solver-stability.md",
            "GAMG: Solving for p, Initial residual = 0.1, Final residual = 3e+12, No Iterations 20 | SOLVER_DIVERGENCE | WARNING | solver-stability.md",
            "Courant Number mean: 0.15 max: 3.76 | NUMERICAL_INSTABILITY | WARNING | solver-stability.md",
            "Numerical instability detected | NUMERICAL_INSTABILITY | ERROR | solver-stability.md"
    })
    void diagnosesRecoverableIssuesAndRetrievesLocalSolutions(
            String line, ErrorType type, Severity severity, String document) {
        var report = local.diagnose("Time = 10\n" + line);
        assertEquals(Source.RULES, report.source());
        assertEquals(1, report.findings().size());
        var issue = report.findings().getFirst();
        assertEquals(type, issue.type());
        assertEquals(severity, issue.severity());
        assertTrue(issue.isRecoverable());
        assertEquals(2, issue.lineNumber());
        assertFalse(issue.actions().isEmpty());
        assertEquals(List.of(document), report.retrievedDocuments());
    }

    @Test
    void handlesMultilineFatalBlocksAndDuplicateParallelOutput() {
        var report = local.diagnose("""
                [0] --> FOAM FATAL IO ERROR:
                [0] cannot find file "/private/case/system/controlDict"
                [1] --> FOAM FATAL IO ERROR:
                [1] cannot find file "/private/case/system/controlDict"
                --> FOAM FATAL ERROR:
                Cannot find patchField entry for outlet
                """);
        assertEquals(List.of(MISSING_CONFIGURATION, BOUNDARY_CONDITION),
                report.findings().stream().map(DiagnosisReport.Finding::type).toList());
        assertEquals(2, report.findings().getFirst().lineNumber());
        assertEquals(6, report.findings().getLast().lineNumber());
        assertFalse(report.toString().contains("/private/"));
    }

    @Test
    void criticalEvidenceReplacesWarningsAndKeepsOtherTypes() {
        var report = local.diagnose("""
                Courant Number mean: 0.01 max: 1.7
                Failed 1 mesh checks.
                GAMG: Solving for p, Initial residual = 1, Final residual = nan, No Iterations 3
                Floating point exception (core dumped)
                """);
        assertEquals(2, report.findings().size());
        var critical = report.findings().getFirst();
        assertEquals(NUMERICAL_INSTABILITY, critical.type());
        assertEquals(Severity.CRITICAL, critical.severity());
        assertEquals(3, critical.lineNumber());
        assertFalse(critical.isRecoverable());
        assertEquals(REQUEST_MANUAL_REVIEW, critical.actions().getFirst());
        assertEquals(MESH_ERROR, report.findings().getLast().type());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "FOAM FATAL ERROR:\nUnexpected internal failure",
            "***Zero or negative cell volume detected for cell 13",
            "Segmentation fault (core dumped)",
            "Floating point exception (core dumped)",
            "#3 Foam::sigFpe::sigHandler(int)"
    })
    void criticalFailuresRequireManualReviewWithoutAGroqCall(String log) {
        var report = new OpenFoamLogDiagnoser(prompt -> fail("Unexpected model call")).diagnose(log);
        var issue = report.findings().getFirst();
        assertFalse(issue.isRecoverable());
        assertEquals(REQUEST_MANUAL_REVIEW, issue.actions().getFirst());
        assertEquals(Source.RULES, report.source());
    }

    @Test
    void normalDiagnosticsAndStartupBannerDoNotTriggerAdvice() {
        var report = new OpenFoamLogDiagnoser(prompt -> fail("Unexpected model call")).diagnose("""
                trapFpe: Floating point exception trapping enabled (FOAM_SIGFPE).
                Mesh OK.
                Courant Number mean: 0.05 max: 0.3
                smoothSolver: Solving for Ux, Initial residual = 1, Final residual = 4e-06, No Iterations 2
                time step continuity errors : sum local = 1e-07, global = 1e-11, cumulative = 4e-10
                SIMPLE solution converged in 45 iterations
                End
                """);
        assertTrue(report.findings().isEmpty());
        assertTrue(report.retrievedDocuments().isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void rejectsMissingInput(String log) {
        assertThrows(IllegalArgumentException.class, () -> local.diagnose(log));
    }
}
