package io.github.kenkanike.meteor.core.redact;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes secrets and personal details from text before it is sent to an AI provider.
 *
 * <p>Specs, headers and {@code .jmx} files often carry real tokens in examples, defaults or recorded requests.
 * The redactor errs on the side of removing too much: a lost example costs a little accuracy, a leaked key costs
 * far more. It replaces values, never names, so the model still sees which headers and fields exist.
 */
public final class Redactor {

    /** What every removed value becomes. */
    public static final String MASK = "[REDACTED]";

    private static final String SENSITIVE_NAME =
            "(?:[A-Za-z0-9_.-]*(?:authorization|token|secret|passw(?:or)?d|pwd|api[_-]?key|apikey|access[_-]?key|"
            + "private[_-]?key|client[_-]?secret|session|cookie|signature|credential)[A-Za-z0-9_.-]*)";

    private static final List<Rule> RULES = List.of(
            // PEM blocks of any kind of private key.
            new Rule(Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"), MASK),
            // Authorization schemes.
            new Rule(Pattern.compile("(?i)\\b(Bearer|Basic|Digest|Token)\\s+[A-Za-z0-9._~+/=-]{8,}"), "$1 " + MASK),
            // JSON Web Tokens.
            new Rule(Pattern.compile("\\beyJ[A-Za-z0-9_-]{5,}\\.eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*"), MASK),
            // Well-known key formats.
            new Rule(Pattern.compile("\\b(?:sk-[A-Za-z0-9_-]{16,}|gsk_[A-Za-z0-9]{16,}|AIza[0-9A-Za-z_-]{30,}"
                    + "|gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|xox[abpr]-[A-Za-z0-9-]{10,}"
                    + "|AKIA[0-9A-Z]{16}|mtr_[A-Za-z0-9_-]{20,})\\b"), MASK),
            // "name": "value" in JSON, where the name looks sensitive.
            new Rule(Pattern.compile("(?i)(\"" + SENSITIVE_NAME + "\"\\s*:\\s*)\"(?:[^\"\\\\]|\\\\.)*\""), "$1\"" + MASK + "\""),
            // name: value or name = value in YAML, headers and properties.
            new Rule(Pattern.compile("(?im)^([ \\t]*-?[ \\t]*" + SENSITIVE_NAME + "[ \\t]*[:=][ \\t]*)(?![\\[{|>][ \\t]*$)(\\S.*)$"),
                    "$1" + MASK),
            // ?token=... and &password=... in URLs.
            new Rule(Pattern.compile("(?i)([?&;]" + SENSITIVE_NAME + "=)[^&#\\s\"'<]+"), "$1" + MASK),
            // JMeter stores header and argument values in stringProp elements after the name.
            new Rule(Pattern.compile("(?is)(<stringProp name=\"(?:Header\\.name|Argument\\.name)\">" + SENSITIVE_NAME
                    + "</stringProp>\\s*<stringProp name=\"(?:Header\\.value|Argument\\.value)\">)[^<]*"), "$1" + MASK),
            // user:password@ in URLs.
            new Rule(Pattern.compile("(?i)(\\b[a-z][a-z0-9+.-]*://)[^/\\s:@]+:[^/\\s@]+@"), "$1" + MASK + "@"),
            // Email addresses.
            new Rule(Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), "[email]"));

    private Redactor() {
    }

    /**
     * Returns the text with secrets and email addresses replaced.
     *
     * @param text any text, such as an OpenAPI spec, headers or a {@code .jmx} file
     * @return the cleaned text
     */
    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String out = text;
        for (Rule rule : RULES) {
            out = rule.pattern().matcher(out).replaceAll(rule.replacement());
        }
        return out;
    }

    /**
     * Counts how many values {@link #redact(String)} would replace, for logs and the user's notes.
     *
     * @param text any text
     * @return number of replacements
     */
    public static int countFindings(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        String out = text;
        for (Rule rule : RULES) {
            Matcher m = rule.pattern().matcher(out);
            while (m.find()) {
                count++;
            }
            out = m.replaceAll(rule.replacement());
        }
        return count;
    }

    private record Rule(Pattern pattern, String replacement) {
    }
}
