package io.github.kenkanike.meteor.core.analysis;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks that every number in an AI-written report comes from the facts it was given.
 *
 * <p>Models sometimes invent figures. A report that quotes a number the facts don't hold is rejected, so the user
 * never acts on a made-up value. Percentile names (p50, p95), list numbers and small counts up to ten are allowed.
 */
public final class NumberCheck {

    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z0-9_.])(-?\\d{1,3}(?:,\\d{3})+|-?\\d+(?:\\.\\d+)?)(?![A-Za-z0-9_])");
    private static final Pattern PERCENTILE = Pattern.compile("(?i)\\bp(50|90|95|99)\\b");
    private static final Pattern LIST_MARKER = Pattern.compile("(?m)^\\s*\\d+[.)]\\s");

    private NumberCheck() {
    }

    /**
     * Finds the numbers in a report that match no fact.
     *
     * @param report the report text
     * @param facts the numbers the report may use
     * @return numbers not found in the facts, in the order they appear
     */
    public static List<String> unknownNumbers(String report, Collection<? extends Number> facts) {
        String text = LIST_MARKER.matcher(PERCENTILE.matcher(report).replaceAll("pN")).replaceAll("- ");
        Set<String> unknown = new LinkedHashSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            String raw = m.group(1);
            double value = Double.parseDouble(raw.replace(",", ""));
            if (!allowed(value, facts)) {
                unknown.add(raw);
            }
        }
        return new ArrayList<>(unknown);
    }

    private static boolean allowed(double value, Collection<? extends Number> facts) {
        double abs = Math.abs(value);
        if (abs <= 10 && value == Math.rint(value)) {
            return true;
        }
        for (Number fact : facts) {
            double f = fact.doubleValue();
            double a = Math.abs(f);
            if (matches(abs, a) || matches(abs, a / 1000.0) || matches(abs, a / 60.0) || matches(abs, a / 60_000.0)) {
                return true;
            }
        }
        return false;
    }

    /** Same value after rounding: within 1% or 0.5 of the fact. Also covers ms or seconds written as seconds or minutes. */
    private static boolean matches(double value, double fact) {
        return Math.abs(value - fact) <= Math.max(0.5, fact * 0.01) || Math.abs(value - Math.round(fact * 10) / 10.0) < 0.05;
    }
}
