package io.github.kenkanike.meteor.core.jmeter;

import java.util.List;
import java.util.Set;

/**
 * What a safety inspection of a {@code .jmx} file found.
 *
 * @param hosts fixed request hosts, lower case
 * @param findings elements and functions that need the user's permission to run
 */
public record JmxReport(Set<String> hosts, List<JmxFinding> findings) {

    public JmxReport {
        hosts = Set.copyOf(hosts);
        findings = List.copyOf(findings);
    }

    /**
     * Whether the file runs code beyond plain HTTP requests.
     *
     * @return true when a script element or script function was found
     */
    public boolean runsScripts() {
        return findings.stream().anyMatch(f -> f.kind() != JmxFinding.Kind.DYNAMIC_HOST);
    }
}
