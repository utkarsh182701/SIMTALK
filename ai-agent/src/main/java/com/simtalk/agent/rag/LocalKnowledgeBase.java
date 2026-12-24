package com.simtalk.agent.rag;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Small, read-only BM25 index shared across requests, including inside the packaged JAR. */
public final class LocalKnowledgeBase {
    private static final double K1 = 1.2;
    private static final double B = 0.75;
    private static final Pattern WORD = Pattern.compile("[a-z]{2,}");
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "to", "in", "of", "is", "at", "an", "for", "and", "or", "by", "on",
            "with", "from", "through", "this", "can", "as", "it", "are", "how", "does", "what");

    public record Document(String filename, String text) {}

    private record Indexed(Document document, Map<String, Integer> counts, int length) {}
    private record Match(Document document, double score) {}

    private static final List<Indexed> INDEX = List.of(
            "pipe-flow.md", "reynolds-number.md", "si-units.md", "openfoam-solvers.md",
            "boundary-conditions.md", "simulation-errors.md", "case-files.md", "solver-stability.md")
            .stream().map(LocalKnowledgeBase::load).toList();
    private static final double AVERAGE_LENGTH = INDEX.stream().mapToInt(Indexed::length).average().orElseThrow();
    private static final Map<String, Double> IDF = inverseDocumentFrequencies();

    private LocalKnowledgeBase() {}

    /** Rank positive matches only. Ties use filename order for reproducible prompts. */
    public static List<Document> retrieve(String query) {
        var terms = countTerms(query).keySet();
        return INDEX.stream()
                .map(entry -> new Match(entry.document(), score(entry, terms)))
                .filter(match -> match.score() > 0)
                .sorted(Comparator.comparingDouble(Match::score).reversed()
                        .thenComparing(match -> match.document().filename()))
                .limit(3)
                .map(Match::document)
                .toList();
    }

    private static Indexed load(String filename) {
        try (var input = LocalKnowledgeBase.class.getResourceAsStream("/knowledge/" + filename)) {
            if (input == null) {
                throw new IllegalStateException("Missing knowledge document " + filename);
            }
            String markdown = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            // Keep citations available locally without ranking or transmitting URLs.
            String text = markdown.split("(?m)^## References\\s*$", 2)[0].strip();
            var counts = countTerms(text);
            int length = counts.values().stream().mapToInt(Integer::intValue).sum();
            return new Indexed(new Document(filename, text), counts, length);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + filename, e);
        }
    }

    private static Map<String, Integer> countTerms(String text) {
        Map<String, Integer> counts = new HashMap<>();
        var words = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (words.find()) {
            String term = switch (words.group()) {
                case "pipes" -> "pipe";
                case "flows", "flowing" -> "flow";
                case "metre", "meter", "meters" -> "metres";
                case "millimeter", "millimetre", "millimeters", "millimetres" -> "mm";
                case "centimeter", "centimetre", "centimeters", "centimetres" -> "cm";
                case "solver" -> "solvers";
                case "error" -> "errors";
                default -> words.group();
            };
            if (!STOP_WORDS.contains(term)) {
                counts.merge(term, 1, Integer::sum);
            }
        }
        return counts;
    }

    private static Map<String, Double> inverseDocumentFrequencies() {
        Map<String, Double> frequencies = new HashMap<>();
        for (var entry : INDEX) {
            for (String term : entry.counts().keySet()) {
                frequencies.merge(term, 1.0, Double::sum);
            }
        }
        frequencies.replaceAll((term, count) -> Math.log1p((INDEX.size() - count + 0.5) / (count + 0.5)));
        return frequencies;
    }

    private static double score(Indexed entry, Set<String> terms) {
        double normalization = K1 * (1 - B + B * entry.length() / AVERAGE_LENGTH);
        double score = 0;
        for (String term : terms) {
            int frequency = entry.counts().getOrDefault(term, 0);
            if (frequency > 0) {
                score += IDF.get(term) * frequency * (K1 + 1) / (frequency + normalization);
            }
        }
        return score;
    }
}
