package io.github.kenkanike.meteor.core.jmeter;

import java.util.List;
import java.util.Map;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * An indented outline of a {@code .jmx} file: each element's type, name and the few settings that shape the load.
 *
 * <p>The outline is read from the XML only; no JMeter class is loaded and nothing runs. It is what the AI sees when
 * asked to explain a file, so it leaves out bodies, headers and script text.
 */
public final class JmxOutline {

    /** Most lines in an outline. */
    public static final int MAX_LINES = 200;

    private static final Map<String, List<String>> SETTINGS = Map.of(
            "ThreadGroup", List.of("ThreadGroup.num_threads", "ThreadGroup.ramp_time", "ThreadGroup.duration",
                    "ThreadGroup.scheduler"),
            "HTTPSamplerProxy", List.of("HTTPSampler.method", "HTTPSampler.protocol", "HTTPSampler.domain",
                    "HTTPSampler.port", "HTTPSampler.path"),
            "LoopController", List.of("LoopController.loops", "LoopController.continue_forever"),
            "ConstantTimer", List.of("ConstantTimer.delay"),
            "UniformRandomTimer", List.of("ConstantTimer.delay", "RandomTimer.range"),
            "GaussianRandomTimer", List.of("ConstantTimer.delay", "RandomTimer.range"),
            "ResponseAssertion", List.of("Assertion.test_field"),
            "CSVDataSet", List.of("variableNames"));

    private JmxOutline() {
    }

    /**
     * Builds the outline.
     *
     * @param xml the {@code .jmx} file
     * @return one line per element, indented by depth
     */
    public static String of(String xml) {
        Document doc = JmxFiles.parseSafely(xml);
        StringBuilder out = new StringBuilder();
        int[] lines = {0};
        Element root = doc.getDocumentElement();
        for (Element tree : children(root, "hashTree")) {
            walk(tree, 0, out, lines);
        }
        if (lines[0] >= MAX_LINES) {
            out.append("(the rest of the file was left out)\n");
        }
        return out.toString();
    }

    private static void walk(Element hashTree, int depth, StringBuilder out, int[] lines) {
        NodeList nodes = hashTree.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (!(nodes.item(i) instanceof Element element)) {
                continue;
            }
            if ("hashTree".equals(element.getTagName())) {
                walk(element, depth + 1, out, lines);
                continue;
            }
            if (lines[0] >= MAX_LINES) {
                return;
            }
            String type = simple(element.getAttribute("testclass").isEmpty()
                    ? element.getTagName() : element.getAttribute("testclass"));
            out.append("  ".repeat(depth)).append("- ").append(type);
            String name = clean(element.getAttribute("testname"));
            if (!name.isEmpty()) {
                out.append(" \"").append(name).append('"');
            }
            if ("false".equals(element.getAttribute("enabled"))) {
                out.append(" (disabled)");
            }
            for (String setting : SETTINGS.getOrDefault(type, List.of())) {
                String value = property(element, setting);
                if (value != null && !value.isEmpty()) {
                    out.append(' ').append(setting.substring(setting.indexOf('.') + 1)).append('=').append(clean(value));
                }
            }
            out.append('\n');
            lines[0]++;
        }
    }

    private static String property(Element element, String name) {
        NodeList nodes = element.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node n = nodes.item(i);
            if (n instanceof Element e && name.equals(e.getAttribute("name")) && e.getParentNode() == element) {
                return e.getTextContent();
            }
        }
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element e && name.equals(e.getAttribute("name"))) {
                return e.getTextContent();
            }
        }
        return null;
    }

    private static List<Element> children(Element parent, String tag) {
        java.util.ArrayList<Element> out = new java.util.ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element e && tag.equals(e.getTagName())) {
                out.add(e);
            }
        }
        return out;
    }

    private static String simple(String testClass) {
        int dot = testClass.lastIndexOf('.');
        return dot >= 0 ? testClass.substring(dot + 1) : testClass;
    }

    private static String clean(String text) {
        String t = text.replaceAll("\\s+", " ").strip();
        return t.length() <= 120 ? t : t.substring(0, 120);
    }
}
