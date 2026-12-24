package com.simtalk.agent.diagnosis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.regex.Pattern;

import com.simtalk.agent.diagnosis.DiagnosisReport.ErrorType;
import com.simtalk.agent.diagnosis.DiagnosisReport.Finding;
import com.simtalk.agent.diagnosis.DiagnosisReport.Severity;

import static com.simtalk.agent.diagnosis.CorrectiveAction.*;
import static com.simtalk.agent.diagnosis.DiagnosisReport.ErrorType.*;
import static com.simtalk.agent.diagnosis.DiagnosisReport.Severity.*;

/** Keep the first occurrence of the most severe symptom of each type. */
final class OpenFoamLogRules {
    private record Rule(ErrorType type, Severity severity, String summary,
                        Pattern pattern, List<CorrectiveAction> actions) {
        Rule(ErrorType type, Severity severity, String summary, String regex, CorrectiveAction... actions) {
            this(type, severity, summary, Pattern.compile(regex, Pattern.CASE_INSENSITIVE), List.of(actions));
        }
    }

    private static final List<Rule> RULES = List.of(
            new Rule(MESH_ERROR, CRITICAL, "Invalid cell volume or inverted mesh geometry",
                    "(?:zero|negative|non-positive) (?:cell )?volume|inward.pointing faces|block .{0,300}inside.out",
                    REQUEST_MANUAL_REVIEW, CHECK_BLOCK_GEOMETRY, REVIEW_MESH_QUALITY),
            new Rule(MESH_ERROR, ERROR, "Mesh quality or topology check failed",
                    "failed [1-9]\\d* mesh (?:geometry |topology )?checks?|mesh (?:check )?failed|invalid mesh"
                    + "|mesh (?:quality )?error|[1-9]\\d* severely skew faces|highly skewed|illegal faces detected"
                    + "|highly non-orthogonal|severe non-orthogonality|[1-9]\\d* faces with high skewness",
                    REVIEW_MESH_QUALITY, CHECK_BLOCK_GEOMETRY),
            new Rule(MISSING_CONFIGURATION, ERROR, "Missing configuration file or case dictionary",
                    "(?:cannot|could not|unable to|failed to) (?:find|open|read) (?:the )?(?:file|dictionary)"
                    + "|no such file or directory|file not found|missing (?:configuration |config )?file"
                    + "|(?:controlDict|fvSchemes|fvSolution|transportProperties).{0,100}(?:not found|missing)"
                    + "|missing (?:controlDict|fvSchemes|fvSolution|transportProperties)",
                    VERIFY_CASE_LAYOUT, RESTORE_CONFIGURATION),
            new Rule(BOUNDARY_CONDITION, ERROR, "Missing boundary patch entry or incompatible patch field type",
                    "cannot find patch(?:field)?|inconsistent patch and patchfield|unknown .{0,80}patchfield type"
                    + "|(?:incorrect|invalid|unknown|incompatible|missing) boundary condition"
                    + "|(?:keyword|entry) ['\"]?boundaryField['\"]? (?:is )?(?:undefined|missing|not found)"
                    + "|boundary condition (?:error|mismatch)|missing patch(?:field)? entry",
                    MATCH_PATCH_NAMES, REVIEW_PATCH_TYPES),
            new Rule(SOLVER_DIVERGENCE, ERROR, "Solver divergence or growing residuals",
                    "\\bdiverg(?:ed|ing)\\b|(?:solver|solution|residuals?) divergence|divergence detected"
                    + "|(?:growing|increasing|rising) residuals?|residuals? (?:are )?(?:growing|increasing|rising)",
                    CHECK_RESIDUALS, REVIEW_RELAXATION, REVIEW_MESH_QUALITY),
            new Rule(SOLVER_DIVERGENCE, WARNING, "Solver reported non-convergence",
                    "(?:did not|failed to|not) converge\\w*|non.convergence",
                    CHECK_RESIDUALS, REVIEW_RELAXATION),
            new Rule(NUMERICAL_INSTABILITY, CRITICAL, "Floating point exception or non-finite numerical result",
                    "floating.point exception(?! trapping)|\\bsigfpe\\b|division by zero"
                    + "|\\bnan\\b|(?:=|:)\\s*[-+]?inf(?:inity)?\\b",
                    REQUEST_MANUAL_REVIEW, CHECK_INITIAL_FIELDS, REVIEW_MESH_QUALITY),
            new Rule(NUMERICAL_INSTABILITY, ERROR, "Numerical instability or excessive Courant number",
                    "numerical instabilit|numerically unstable|courant number (?:too high|exceed)|unstable time.step",
                    CHECK_INITIAL_FIELDS, REVIEW_TIME_STEP, REVIEW_MESH_QUALITY),
            new Rule(UNKNOWN_FATAL, CRITICAL, "Fatal process failure",
                    "segmentation fault|\\bsigsegv\\b|out of memory", REQUEST_MANUAL_REVIEW));

    private static final Pattern FATAL = Pattern.compile("(?i)\\b(?:FOAM )?FATAL (?:IO )?ERROR\\b");
    private static final String NUMBER = "((?:\\d++(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?)";
    private static final Pattern COURANT = Pattern.compile("(?i)Courant Number.{0,100}max:\\s*" + NUMBER);
    private static final Pattern RESIDUALS = Pattern.compile(
            "(?i)Initial residual\\s*=\\s*" + NUMBER + ",\\s*Final residual\\s*=\\s*" + NUMBER);

    private OpenFoamLogRules() {}

    static List<Finding> detect(String log) {
        var findings = new EnumMap<ErrorType, Finding>(ErrorType.class);
        var unresolved = new ArrayList<Integer>();
        var lines = log.lines().iterator();
        int lineNumber = 0;
        while (lines.hasNext()) {
            String line = lines.next();
            lineNumber++;
            // OpenFOAM prints a generic fatal header before the specific error.
            if (FATAL.matcher(line).find()) {
                unresolved.add(lineNumber);
            }
            // Heuristics for review only. Stability limits depend on the numerical scheme.
            var courant = COURANT.matcher(line);
            if (courant.find() && Double.parseDouble(courant.group(1)) > 1.0) {
                findings.putIfAbsent(NUMERICAL_INSTABILITY, new Finding(NUMERICAL_INSTABILITY, WARNING,
                        lineNumber, "Maximum Courant number exceeds one. Check the scheme's stability limit",
                        List.of(REVIEW_TIME_STEP, REVIEW_MESH_QUALITY)));
            }
            var residuals = RESIDUALS.matcher(line);
            if (residuals.find()) {
                double initial = Double.parseDouble(residuals.group(1));
                double last = Double.parseDouble(residuals.group(2));
                if (last > 1.0 && last > initial * 100) {
                    findings.putIfAbsent(SOLVER_DIVERGENCE, new Finding(SOLVER_DIVERGENCE, WARNING,
                            lineNumber, "Large residual growth within a linear solver step",
                            List.of(CHECK_RESIDUALS, REVIEW_RELAXATION)));
                }
            }
            for (Rule rule : RULES) {
                if (!rule.pattern().matcher(line).find()) {
                    continue;
                }
                if (!unresolved.isEmpty() && lineNumber - unresolved.getLast() <= 3) {
                    unresolved.removeLast();
                }
                Finding previous = findings.get(rule.type());
                if (previous == null || rule.severity().compareTo(previous.severity()) > 0) {
                    findings.put(rule.type(), new Finding(rule.type(), rule.severity(), lineNumber,
                            rule.summary(), rule.actions()));
                }
            }
        }
        if (!unresolved.isEmpty()) {
            findings.putIfAbsent(UNKNOWN_FATAL, new Finding(UNKNOWN_FATAL, CRITICAL, unresolved.getFirst(),
                    "Unrecognized fatal OpenFOAM error", List.of(REQUEST_MANUAL_REVIEW)));
        }
        return findings.values().stream()
                .sorted(Comparator.comparing(Finding::severity).reversed().thenComparingInt(Finding::lineNumber))
                .toList();
    }
}
