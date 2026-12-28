package io.github.kenkanike.meteor.runner.engine;

import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.util.ArrayList;
import java.util.List;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerBase;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jorphan.collections.HashTree;
import org.apache.jorphan.collections.SearchByClass;

/**
 * Brings an uploaded {@code .jmx} test inside Meteor's limits before it runs.
 *
 * <ul>
 *   <li>Thread counts are scaled down so all groups together stay within the user cap.</li>
 *   <li>Every thread group runs on a schedule no longer than the duration cap.</li>
 *   <li>HTTP samplers never follow redirects, so a request can't be bounced to another host.</li>
 * </ul>
 */
public final class JmxHardening {

    private JmxHardening() {
    }

    /**
     * Applies the caps to a loaded tree, in place.
     *
     * @param tree the test tree
     * @param caps the limits
     */
    public static void apply(HashTree tree, RunCaps caps) {
        List<ThreadGroup> groups = find(tree, ThreadGroup.class);
        int total = groups.stream().mapToInt(ThreadGroup::getNumThreads).sum();
        if (total > caps.maxUsers()) {
            double scale = (double) caps.maxUsers() / total;
            for (ThreadGroup group : groups) {
                group.setNumThreads(Math.max(1, (int) Math.floor(group.getNumThreads() * scale)));
            }
        }
        for (ThreadGroup group : groups) {
            long wanted = group.getScheduler() ? group.getDuration() : 0;
            group.setScheduler(true);
            group.setDuration(wanted <= 0 ? caps.maxDurationSeconds() : Math.min(wanted, caps.maxDurationSeconds()));
            group.setDelay(0);
            if (group.getRampUp() > caps.maxDurationSeconds()) {
                group.setRampUp(caps.maxDurationSeconds());
            }
        }
        for (HTTPSamplerBase sampler : find(tree, HTTPSamplerBase.class)) {
            sampler.setFollowRedirects(false);
            sampler.setAutoRedirects(false);
            sampler.setImageParser(false);
        }
    }

    private static <T> List<T> find(HashTree tree, Class<T> type) {
        SearchByClass<T> search = new SearchByClass<>(type);
        tree.traverse(search);
        return new ArrayList<>(search.getSearchResults());
    }
}
