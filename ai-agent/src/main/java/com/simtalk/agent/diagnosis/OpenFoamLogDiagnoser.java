package com.simtalk.agent.diagnosis;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import com.simtalk.agent.diagnosis.DiagnosisReport.Finding;
import com.simtalk.agent.diagnosis.DiagnosisReport.Source;
import com.simtalk.agent.rag.LocalKnowledgeBase;
import com.simtalk.agent.rag.LocalKnowledgeBase.Document;

/** Read-only diagnosis. Only rule-generated summaries and local notes can reach Groq. */
public final class OpenFoamLogDiagnoser {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final @Nullable ChatModel groq;

    public OpenFoamLogDiagnoser() {
        this(null);
    }

    public OpenFoamLogDiagnoser(@Nullable ChatModel groq) {
        this.groq = groq;
    }

    public DiagnosisReport diagnose(String log) {
        if (log == null || log.isBlank()) {
            throw new IllegalArgumentException("OpenFOAM log is required");
        }
        var findings = OpenFoamLogRules.detect(log);
        var notes = findings.stream()
                .flatMap(finding -> LocalKnowledgeBase.retrieve(finding.summary()).stream().limit(1))
                .distinct().toList();
        var filenames = notes.stream().map(Document::filename).toList();
        var recoverable = findings.stream().filter(Finding::isRecoverable).toList();
        if (groq == null || recoverable.isEmpty()) {
            return new DiagnosisReport(findings, Source.RULES, filenames);
        }

        try {
            String reply = groq.call(new SystemMessage(instructions(notes)), new UserMessage(options(recoverable)));
            return new DiagnosisReport(recommend(findings, reply), Source.GROQ, filenames);
        } catch (RuntimeException unavailableOrInvalid) {
            // No raw provider error, log content or generated prose is returned to the caller.
            return new DiagnosisReport(findings, Source.RULES_FALLBACK, filenames);
        }
    }

    private static String instructions(List<Document> notes) {
        var text = new StringBuilder("""
                Prioritize safe human review actions for each OpenFOAM finding using the reference notes.
                Return only one JSON object. Each key must be a supplied error type. Its value must be
                a nonempty array of distinct action IDs selected from that type's options, most useful first.
                Cover every supplied type. Do not provide commands, explanations or any other properties.
                """);
        for (Document note : notes) {
            text.append("\n[").append(note.filename()).append("]\n").append(note.text()).append("\n");
        }
        return text.toString();
    }

    private static String options(List<Finding> findings) {
        var text = new StringBuilder();
        for (Finding finding : findings) {
            text.append(finding.type()).append(" - ").append(finding.summary()).append("\n");
            for (var action : finding.actions()) {
                text.append(action.name()).append(" - ").append(action.description()).append("\n");
            }
        }
        return text.toString();
    }

    private static List<Finding> recommend(List<Finding> findings, String reply) {
        var result = JSON.readTree(reply);
        if (!result.isObject() || result.size() != findings.stream().filter(Finding::isRecoverable).count()) {
            throw new IllegalArgumentException("Expected one selection per recoverable finding");
        }
        var recommendations = new ArrayList<Finding>();
        for (var finding : findings) {
            if (!finding.isRecoverable()) {
                recommendations.add(finding);
                continue;
            }
            var ids = result.get(finding.type().name());
            if (ids == null || !ids.isArray() || ids.isEmpty() || ids.size() > finding.actions().size()) {
                throw new IllegalArgumentException("Invalid selection");
            }
            var actions = new ArrayList<CorrectiveAction>();
            for (var id : ids) {
                if (!id.isString()) {
                    throw new IllegalArgumentException("Expected an action ID");
                }
                var action = CorrectiveAction.valueOf(id.asString());
                if (!finding.actions().contains(action) || actions.contains(action)) {
                    throw new IllegalArgumentException("Action not permitted for this finding");
                }
                actions.add(action);
            }
            recommendations.add(new Finding(finding.type(), finding.severity(), finding.lineNumber(),
                    finding.summary(), actions));
        }
        return recommendations;
    }
}
