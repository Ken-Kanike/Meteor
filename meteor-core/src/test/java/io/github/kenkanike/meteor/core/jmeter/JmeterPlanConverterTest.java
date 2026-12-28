package io.github.kenkanike.meteor.core.jmeter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.jmeter.protocol.http.control.HeaderManager;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jmeter.timers.ConstantTimer;
import org.apache.jorphan.collections.HashTree;
import org.junit.jupiter.api.Test;

class JmeterPlanConverterTest {

    private static final String AGENT = "Meteor/0.1.0 (run 7)";

    private static Step get(String name, String url, int thinkMs) {
        return new Step(name, HttpMethod.GET, URI.create(url), Map.of(), null, thinkMs);
    }

    private static MeteorPlan plan() {
        Scenario buy = new Scenario("Buy", 3, List.of(
                get("List products", "https://shop.example.com/api/products?page=2", 1500),
                new Step("Add to cart", HttpMethod.POST, URI.create("https://shop.example.com:8443/api/cart"),
                        Map.of("Content-Type", "application/json", "user-agent", "spoofed"), "{\"id\":7}", 0)));
        Scenario browse = new Scenario("Browse", 1, List.of(get("Home", "http://www.example.com", 0)));
        return new MeteorPlan("Checkout", List.of(buy, browse), new LoadProfile(100, 60, 240), List.of());
    }

    private static List<Object> children(HashTree tree, Object node) {
        return new ArrayList<>(tree.list(List.of(node)));
    }

    @Test
    void buildsOneThreadGroupPerScenarioUnderTheTestPlan() {
        HashTree tree = JmeterPlanConverter.toTestTree(plan(), AGENT);

        Object root = tree.getArray()[0];
        assertThat(root).isInstanceOf(TestPlan.class);
        assertThat(((TestPlan) root).getName()).isEqualTo("Checkout");

        List<Object> groups = new ArrayList<>(tree.getTree(root).list());
        assertThat(groups).hasSize(2).allMatch(ThreadGroup.class::isInstance);
        ThreadGroup buy = (ThreadGroup) groups.get(0);
        assertThat(buy.getName()).isEqualTo("Buy");
        assertThat(buy.getNumThreads()).isEqualTo(75);
        assertThat(buy.getRampUp()).isEqualTo(60);
        assertThat(buy.getScheduler()).isTrue();
        assertThat(buy.getDuration()).isEqualTo(300);
        assertThat(((ThreadGroup) groups.get(1)).getNumThreads()).isEqualTo(25);
    }

    @Test
    void mapsStepsToSamplersWithoutFollowingRedirects() {
        HashTree tree = JmeterPlanConverter.toTestTree(plan(), AGENT);
        HashTree planTree = tree.getTree(tree.getArray()[0]);
        Object buy = planTree.getArray()[0];
        List<Object> samplers = new ArrayList<>(planTree.getTree(buy).list());

        HTTPSamplerProxy list = (HTTPSamplerProxy) samplers.get(0);
        assertThat(list.getProtocol()).isEqualTo("https");
        assertThat(list.getDomain()).isEqualTo("shop.example.com");
        assertThat(list.getPort()).isEqualTo(443);
        assertThat(list.getPath()).isEqualTo("/api/products");
        assertThat(list.getArguments().getArgument(0).getName()).isEqualTo("page");
        assertThat(list.getArguments().getArgument(0).getValue()).isEqualTo("2");
        assertThat(list.getMethod()).isEqualTo("GET");
        assertThat(list.getFollowRedirects()).isFalse();
        assertThat(list.getAutoRedirects()).isFalse();

        HTTPSamplerProxy cart = (HTTPSamplerProxy) samplers.get(1);
        assertThat(cart.getPort()).isEqualTo(8443);
        assertThat(cart.getMethod()).isEqualTo("POST");
        assertThat(cart.getPostBodyRaw()).isTrue();
        assertThat(cart.getArguments().getArgument(0).getValue()).isEqualTo("{\"id\":7}");
    }

    @Test
    void addsMeteorUserAgentThatStepsCannotOverride() {
        HashTree tree = JmeterPlanConverter.toTestTree(plan(), AGENT);
        HashTree planTree = tree.getTree(tree.getArray()[0]);
        HashTree buyTree = planTree.getTree(planTree.getArray()[0]);
        Object cart = buyTree.getArray()[1];

        HeaderManager headers = (HeaderManager) children(buyTree, cart).get(0);
        assertThat(headers.getFirstHeaderNamed("User-Agent").getValue()).isEqualTo(AGENT);
        assertThat(headers.getFirstHeaderNamed("Content-Type").getValue()).isEqualTo("application/json");
        assertThat(headers.size()).isEqualTo(2);
    }

    @Test
    void addsThinkTimeOnlyWhenTheStepAsksForIt() {
        HashTree tree = JmeterPlanConverter.toTestTree(plan(), AGENT);
        HashTree planTree = tree.getTree(tree.getArray()[0]);
        HashTree buyTree = planTree.getTree(planTree.getArray()[0]);

        List<Object> listChildren = children(buyTree, buyTree.getArray()[0]);
        assertThat(listChildren).hasSize(2);
        assertThat(((ConstantTimer) listChildren.get(1)).getDelay()).isEqualTo("1500");
        assertThat(children(buyTree, buyTree.getArray()[1])).hasSize(1);
    }

    @Test
    void defaultsToPort80AndRootPathForPlainHttp() {
        HashTree tree = JmeterPlanConverter.toTestTree(plan(), AGENT);
        HashTree planTree = tree.getTree(tree.getArray()[0]);
        HashTree browseTree = planTree.getTree(planTree.getArray()[1]);
        HTTPSamplerProxy home = (HTTPSamplerProxy) browseTree.getArray()[0];

        assertThat(home.getPort()).isEqualTo(80);
        assertThat(home.getPath()).isEqualTo("/");
    }

    @Test
    void splitsUsersByWeightAndKeepsEveryScenarioAlive() {
        List<Scenario> scenarios = List.of(
                new Scenario("a", 98, List.of(get("x", "https://example.com/", 0))),
                new Scenario("b", 1, List.of(get("x", "https://example.com/", 0))),
                new Scenario("c", 1, List.of(get("x", "https://example.com/", 0))));

        assertThat(JmeterPlanConverter.splitUsers(10, scenarios)).containsExactly(9, 1, 1);
        assertThat(JmeterPlanConverter.splitUsers(101, scenarios)).containsExactly(99, 1, 1);
    }

    @Test
    void rejectsABlankUserAgent() {
        assertThatThrownBy(() -> JmeterPlanConverter.toTestTree(plan(), " "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
