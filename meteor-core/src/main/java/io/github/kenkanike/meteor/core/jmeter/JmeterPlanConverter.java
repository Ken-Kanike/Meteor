package io.github.kenkanike.meteor.core.jmeter;

import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.apache.jmeter.control.LoopController;
import org.apache.jmeter.protocol.http.control.Header;
import org.apache.jmeter.protocol.http.control.HeaderManager;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jmeter.timers.ConstantTimer;
import org.apache.jorphan.collections.HashTree;
import org.apache.jorphan.collections.ListedHashTree;

/**
 * Turns a Meteor plan into a JMeter test tree that {@code StandardJMeterEngine} can run and {@code SaveService} can save.
 *
 * <p>Each scenario becomes one thread group. Virtual users are split across scenarios by weight, every scenario keeps
 * at least one user, and each request carries Meteor's User-Agent. Redirects are not followed, so a request can never
 * leave the hosts the plan names.
 */
public final class JmeterPlanConverter {

    private static final String USER_AGENT = "User-Agent";

    private JmeterPlanConverter() {
    }

    /**
     * Builds the JMeter test tree for a plan.
     *
     * @param plan the plan to convert
     * @param userAgent User-Agent sent with every request
     * @return an ordered test tree rooted at a {@link TestPlan}
     */
    public static HashTree toTestTree(MeteorPlan plan, String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalArgumentException("userAgent must not be blank");
        }
        JmeterEnvironment.ensureInitialized();
        TestPlan testPlan = new TestPlan(plan.name());
        describe(testPlan, "org.apache.jmeter.control.gui.TestPlanGui", TestPlan.class);
        testPlan.setFunctionalMode(false);
        testPlan.setSerialized(false);

        HashTree tree = new ListedHashTree();
        HashTree planTree = tree.add(testPlan);

        List<Scenario> scenarios = plan.scenarios();
        int[] users = splitUsers(plan.load().users(), scenarios);
        for (int i = 0; i < scenarios.size(); i++) {
            Scenario scenario = scenarios.get(i);
            HashTree groupTree = planTree.add(threadGroup(scenario.name(), users[i], plan.load()));
            for (Step step : scenario.steps()) {
                HashTree samplerTree = groupTree.add(sampler(step));
                samplerTree.add(headers(step.headers(), userAgent));
                if (step.thinkTimeMs() > 0) {
                    samplerTree.add(thinkTime(step.thinkTimeMs()));
                }
            }
        }
        return tree;
    }

    /**
     * Splits the plan's users across scenarios in proportion to their weights.
     *
     * <p>Every scenario gets at least one user. Rounding leftovers go to the scenarios listed first.
     *
     * @param totalUsers peak users for the whole plan
     * @param scenarios scenarios with their weights
     * @return users per scenario, in scenario order
     */
    static int[] splitUsers(int totalUsers, List<Scenario> scenarios) {
        int totalWeight = scenarios.stream().mapToInt(Scenario::weight).sum();
        int[] users = new int[scenarios.size()];
        int assigned = 0;
        for (int i = 0; i < users.length; i++) {
            users[i] = Math.max(1, totalUsers * scenarios.get(i).weight() / totalWeight);
            assigned += users[i];
        }
        for (int i = 0; assigned < totalUsers; i = (i + 1) % users.length) {
            users[i]++;
            assigned++;
        }
        return users;
    }

    private static ThreadGroup threadGroup(String name, int users, LoadProfile load) {
        LoopController loop = new LoopController();
        describe(loop, "org.apache.jmeter.control.gui.LoopControlPanel", LoopController.class);
        loop.setLoops(LoopController.INFINITE_LOOP_COUNT);
        loop.setContinueForever(false);

        ThreadGroup group = new ThreadGroup();
        describe(group, "org.apache.jmeter.threads.gui.ThreadGroupGui", ThreadGroup.class);
        group.setName(name);
        group.setNumThreads(users);
        group.setRampUp(load.rampUpSeconds());
        group.setScheduler(true);
        group.setDuration(load.totalSeconds());
        group.setSamplerController(loop);
        return group;
    }

    private static HTTPSamplerProxy sampler(Step step) {
        URI url = step.url();
        String scheme = url.getScheme().toLowerCase();

        HTTPSamplerProxy sampler = new HTTPSamplerProxy();
        describe(sampler, "org.apache.jmeter.protocol.http.control.gui.HttpTestSampleGui", HTTPSamplerProxy.class);
        sampler.setName(step.name());
        sampler.setProtocol(scheme);
        sampler.setDomain(url.getHost());
        sampler.setPort(url.getPort() != -1 ? url.getPort() : scheme.equals("https") ? 443 : 80);
        sampler.setPath(pathWithQuery(url));
        sampler.setMethod(step.method().name());
        sampler.setFollowRedirects(false);
        sampler.setAutoRedirects(false);
        sampler.setUseKeepAlive(true);
        if (step.body() != null && !step.body().isEmpty()) {
            sampler.setPostBodyRaw(true);
            sampler.addNonEncodedArgument("", step.body(), "");
        }
        return sampler;
    }

    private static String pathWithQuery(URI url) {
        String path = url.getRawPath() == null || url.getRawPath().isEmpty() ? "/" : url.getRawPath();
        return url.getRawQuery() == null ? path : path + "?" + url.getRawQuery();
    }

    private static HeaderManager headers(Map<String, String> stepHeaders, String userAgent) {
        HeaderManager manager = new HeaderManager();
        describe(manager, "org.apache.jmeter.protocol.http.gui.HeaderPanel", HeaderManager.class);
        manager.setName("Headers");
        stepHeaders.forEach((name, value) -> {
            if (!name.equalsIgnoreCase(USER_AGENT)) {
                manager.add(new Header(name, value));
            }
        });
        manager.add(new Header(USER_AGENT, userAgent));
        return manager;
    }

    private static ConstantTimer thinkTime(int millis) {
        ConstantTimer timer = new ConstantTimer();
        describe(timer, "org.apache.jmeter.timers.gui.ConstantTimerGui", ConstantTimer.class);
        timer.setName("Think time");
        timer.setDelay(Integer.toString(millis));
        return timer;
    }

    private static void describe(TestElement element, String guiClass, Class<?> testClass) {
        element.setProperty(TestElement.GUI_CLASS, guiClass);
        element.setProperty(TestElement.TEST_CLASS, testClass.getName());
        element.setEnabled(true);
    }
}
