package io.github.kenkanike.meteor.runner.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.jmeter.JmeterEnvironment;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jorphan.collections.ListedHashTree;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class JmxHardeningTest {

    @BeforeAll
    static void init() {
        JmeterEnvironment.ensureInitialized();
    }

    @Test
    void scalesThreadsDownAndCapsDurationAndRedirects() {
        ListedHashTree tree = new ListedHashTree();
        TestPlan plan = new TestPlan("p");
        tree.add(plan);
        ThreadGroup big = group(800);
        ThreadGroup small = group(200);
        HTTPSamplerProxy sampler = new HTTPSamplerProxy();
        sampler.setFollowRedirects(true);
        tree.getTree(plan).add(big).add(sampler);
        tree.getTree(plan).add(small);

        JmxHardening.apply(tree, new RunCaps(500, 600, 50, 30));

        assertThat(big.getNumThreads() + small.getNumThreads()).isLessThanOrEqualTo(500);
        assertThat(small.getNumThreads()).isPositive();
        assertThat(big.getScheduler()).isTrue();
        assertThat(big.getDuration()).isEqualTo(600);
        assertThat(sampler.getFollowRedirects()).isFalse();
        assertThat(sampler.getAutoRedirects()).isFalse();
    }

    @Test
    void keepsAShorterScheduleAsItIs() {
        ListedHashTree tree = new ListedHashTree();
        TestPlan plan = new TestPlan("p");
        tree.add(plan);
        ThreadGroup group = group(10);
        group.setScheduler(true);
        group.setDuration(60);
        tree.getTree(plan).add(group);

        JmxHardening.apply(tree, RunCaps.HOSTED);

        assertThat(group.getNumThreads()).isEqualTo(10);
        assertThat(group.getDuration()).isEqualTo(60);
    }

    private static ThreadGroup group(int threads) {
        ThreadGroup group = new ThreadGroup();
        group.setNumThreads(threads);
        group.setRampUp(1);
        return group;
    }
}
