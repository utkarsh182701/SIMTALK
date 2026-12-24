package com.simtalk.agent.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.simtalk.agent.model.ExtractedParameters;
import com.simtalk.agent.model.SimulationRequest;
import com.simtalk.agent.model.SimulationResponse;

/**
 * Deterministic parser for example prompts such as
 * "Simulate water through a 2 m pipe with a diameter of 10 mm at 0.05 m/s".
 * Measurements require explicit metric units.
 */
public final class MockSimulationParser implements SimulationParser {
    private static final Pattern FLUID = Pattern.compile(
            "\\b(?:water|air|oil|gasoline|ethanol|mercury|steam|nitrogen|hydrogen|glycerin|seawater)\\b");
    private static final Pattern NAMED_FLUID = Pattern.compile("\\bfluid\\s*(?:is\\b|[:=])\\s*([a-z]+)");
    private static final Pattern UNSUPPORTED_FLOW = Pattern.compile("\\b(?:turbulent|transitional)\\b");
    private static final Pattern MEASUREMENT = Pattern.compile(
            "(?<![\\w.+-])(?<number>[+-]?(?:\\d*\\.)?\\d+(?:e[+-]?\\d+)?)\\s*-?\\s*"
            + "(?<unit>mm|cm|m|(?:milli|centi)?met(?:er|re)s?)\\b"
            + "(?<rate>\\s*(?:/|per\\s+)\\s*(?:s|sec|seconds?)\\b)?(?!\\s*/)");
    private static final Pattern DIMENSION_BEFORE = Pattern.compile(
            "\\b(length|diameter)\\s*(?:of|is|[:=])?\\s*$");
    private static final Pattern DIMENSION_AFTER = Pattern.compile(
            "^[\\s-]*(?:in\\s+)?(diameter|wide|long|length|pipe)\\b");

    @Override
    public SimulationResponse parse(SimulationRequest request) {
        String text = request.prompt().toLowerCase(Locale.ROOT);
        List<String> errors = new ArrayList<>();
        String fluid = findFluid(text, errors);
        if (UNSUPPORTED_FLOW.matcher(text).find()) {
            errors.add("Only laminar flow is supported");
        }

        Double length = null;
        Double diameter = null;
        Double velocity = null;
        var measurement = MEASUREMENT.matcher(text);
        while (measurement.find()) {
            double value = Double.parseDouble(measurement.group("number"));
            double metres = switch (measurement.group("unit")) {
                case "mm", "millimeter", "millimeters", "millimetre", "millimetres" -> value / 1000;
                case "cm", "centimeter", "centimeters", "centimetre", "centimetres" -> value / 100;
                default -> value;
            };
            if (measurement.group("rate") != null) {
                velocity = merge("inletVelocityMps", velocity, metres, errors);
                continue;
            }

            // Accept both "diameter of 10 mm" and "10 mm in diameter".
            var before = DIMENSION_BEFORE.matcher(text.substring(0, measurement.start()));
            var after = DIMENSION_AFTER.matcher(text.substring(measurement.end()));
            String label = before.find() ? before.group(1) : after.find() ? after.group(1) : "";
            switch (label) {
                case "diameter", "wide" -> diameter = merge("diameterM", diameter, metres, errors);
                case "length", "long", "pipe" -> length = merge("lengthM", length, metres, errors);
                default -> errors.add("Specify length or diameter for " + measurement.group());
            }
        }
        return SimulationResponse.evaluate(new ExtractedParameters(fluid, length, diameter, velocity),
                errors, SimulationResponse.Source.MOCK);
    }

    private static String findFluid(String text, List<String> errors) {
        var named = NAMED_FLUID.matcher(text);
        String fluid = named.find() ? named.group(1) : null;
        var match = FLUID.matcher(text);
        while (match.find()) {
            if (fluid != null && !fluid.equals(match.group())) {
                errors.add("Specify a single fluid");
                break;
            }
            fluid = match.group();
        }
        return fluid;
    }

    private static double merge(String name, Double previous, double value, List<String> errors) {
        if (previous != null && previous != value) {
            errors.add("Conflicting values for " + name);
        }
        return value;
    }
}
