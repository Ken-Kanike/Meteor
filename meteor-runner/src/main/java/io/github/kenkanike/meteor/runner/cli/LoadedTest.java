package io.github.kenkanike.meteor.runner.cli;

import io.github.kenkanike.meteor.core.plan.PassCriterion;
import java.util.List;
import java.util.Set;
import org.apache.jorphan.collections.HashTree;

/**
 * A test read from disk, ready to run.
 *
 * @param tree JMeter test tree
 * @param hosts hosts it sends requests to
 * @param criteria pass rules, empty for {@code .jmx} files
 */
record LoadedTest(HashTree tree, Set<String> hosts, List<PassCriterion> criteria) {
}
