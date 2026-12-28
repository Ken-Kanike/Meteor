package io.github.kenkanike.meteor.core.jmeter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.apache.jmeter.save.SaveService;
import org.apache.jorphan.collections.HashTree;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Reads, inspects and writes JMeter {@code .jmx} files.
 *
 * <p>{@link #inspect(String)} only parses XML and never creates JMeter elements, so it is safe to call on untrusted
 * uploads. {@link #load(String, boolean)} builds a runnable tree and refuses files that run code unless allowed.
 */
public final class JmxFiles {

    /** Largest {@code .jmx} file accepted: 5 MB. */
    public static final int MAX_BYTES = 5 * 1024 * 1024;

    private static final Set<String> SCRIPT_CLASSES = Set.of(
            "JSR223Sampler", "JSR223PreProcessor", "JSR223PostProcessor", "JSR223Assertion",
            "JSR223Listener", "JSR223Timer",
            "BeanShellSampler", "BeanShellPreProcessor", "BeanShellPostProcessor", "BeanShellAssertion",
            "BeanShellListener", "BeanShellTimer",
            "BSFSampler", "BSFPreProcessor", "BSFPostProcessor", "BSFAssertion", "BSFListener", "BSFTimer",
            "SystemSampler", "JUnitSampler", "JavaSampler");

    private static final Pattern SCRIPT_FUNCTION =
            Pattern.compile("\\$\\{__(groovy|javaScript|BeanShell|jexl2|jexl3)\\(", Pattern.CASE_INSENSITIVE);

    private static final String DOMAIN_PROPERTY = "HTTPSampler.domain";

    private JmxFiles() {
    }

    /**
     * Inspects a {@code .jmx} file without running or instantiating anything.
     *
     * @param xml file content
     * @return hosts it calls and elements that need permission
     * @throws JmxRejectedException when the file is too large, uses a DOCTYPE or isn't valid XML
     */
    public static JmxReport inspect(String xml) {
        Document document = parseSafely(xml);
        List<JmxFinding> findings = new ArrayList<>();
        Set<String> hosts = new TreeSet<>();

        NodeList all = document.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            String testClass = element.getAttribute("testclass");
            if (!testClass.isEmpty() && SCRIPT_CLASSES.contains(simpleName(testClass))) {
                findings.add(new JmxFinding(JmxFinding.Kind.SCRIPT_ELEMENT, label(element),
                        simpleName(testClass) + " runs code on the machine that runs the test"));
            }
            if (DOMAIN_PROPERTY.equals(element.getAttribute("name"))) {
                String host = element.getTextContent().trim();
                if (host.contains("${")) {
                    findings.add(new JmxFinding(JmxFinding.Kind.DYNAMIC_HOST, host,
                            "the host is built from variables, so its ownership can't be checked"));
                } else if (!host.isEmpty()) {
                    hosts.add(host.toLowerCase(Locale.ROOT));
                }
            }
        }

        Matcher matcher = SCRIPT_FUNCTION.matcher(xml);
        Set<String> functions = new TreeSet<>();
        while (matcher.find()) {
            functions.add("__" + matcher.group(1));
        }
        functions.forEach(name -> findings.add(new JmxFinding(JmxFinding.Kind.SCRIPT_FUNCTION, name,
                name + " runs code inside a value")));

        return new JmxReport(hosts, findings);
    }

    /**
     * Loads a {@code .jmx} file into a JMeter test tree.
     *
     * @param xml file content
     * @param allowScripts whether elements and functions that run code may be loaded
     * @return the test tree
     * @throws JmxRejectedException when the file is unsafe, runs scripts without permission, or uses missing plugins
     */
    public static HashTree load(String xml, boolean allowScripts) {
        JmxReport report = inspect(xml);
        if (report.runsScripts() && !allowScripts) {
            throw new JmxRejectedException("this file runs scripts; allow scripts to load it: " + report.findings());
        }
        JmeterEnvironment.ensureInitialized();
        Path file = null;
        try {
            file = Files.createTempFile("meteor-upload", ".jmx");
            Files.writeString(file, xml, StandardCharsets.UTF_8);
            return SaveService.loadTree(file.toFile());
        } catch (IOException | RuntimeException e) {
            throw new JmxRejectedException(
                    "JMeter could not load this file; it may use a plugin Meteor doesn't include", e);
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ignored) {
                    // a leftover temp file is harmless
                }
            }
        }
    }

    /**
     * Writes a test tree as {@code .jmx} XML that the JMeter desktop app can open.
     *
     * @param tree the test tree
     * @return {@code .jmx} content
     */
    public static String write(HashTree tree) {
        JmeterEnvironment.ensureInitialized();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SaveService.saveTree(tree, out);
            return out.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new JmxRejectedException("could not write the test as .jmx", e);
        }
    }

    private static Document parseSafely(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new JmxRejectedException("the .jmx file is empty");
        }
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) {
            throw new JmxRejectedException("the .jmx file is larger than 5 MB");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            Document document = builder.parse(new ByteArrayInputStream(bytes));
            if (!"jmeterTestPlan".equals(document.getDocumentElement().getTagName())) {
                throw new JmxRejectedException("this is not a JMeter test plan");
            }
            return document;
        } catch (SAXException e) {
            throw new JmxRejectedException("the .jmx file is not valid XML or uses a DOCTYPE", e);
        } catch (ParserConfigurationException | IOException e) {
            throw new JmxRejectedException("could not read the .jmx file", e);
        }
    }

    private static String simpleName(String testClass) {
        int dot = testClass.lastIndexOf('.');
        return dot < 0 ? testClass : testClass.substring(dot + 1);
    }

    private static String label(Element element) {
        String name = element.getAttribute("testname");
        return name.isEmpty() ? simpleName(element.getAttribute("testclass")) : name;
    }
}
