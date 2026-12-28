package io.github.kenkanike.meteor.core.jmeter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import org.apache.jmeter.util.JMeterUtils;

/**
 * Prepares the minimal JMeter home folder that JMeter's engine and save service expect.
 *
 * <p>The property files come from the {@code ApacheJMeter_config} artifact on the classpath, so no JMeter install is
 * needed. The folder is created once per JVM.
 */
public final class JmeterEnvironment {

    private static final List<String> CONFIG_FILES = List.of(
            "jmeter.properties", "saveservice.properties", "upgrade.properties",
            "system.properties", "user.properties", "log4j2.xml");

    private static Path home;

    private JmeterEnvironment() {
    }

    /**
     * Creates the JMeter home folder and loads JMeter's properties, if not done yet.
     *
     * @return the JMeter home folder
     */
    public static synchronized Path ensureInitialized() {
        if (home != null) {
            return home;
        }
        try {
            Path dir = Files.createTempDirectory("meteor-jmeter-home");
            Path bin = Files.createDirectories(dir.resolve("bin"));
            for (String name : CONFIG_FILES) {
                try (InputStream in = JmeterEnvironment.class.getResourceAsStream("/bin/" + name)) {
                    if (in == null) {
                        throw new IllegalStateException("JMeter config file missing from classpath: " + name);
                    }
                    Files.copy(in, bin.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            JMeterUtils.setJMeterHome(dir.toString());
            JMeterUtils.loadJMeterProperties(bin.resolve("jmeter.properties").toString());
            JMeterUtils.initLocale();
            // Meteor runs JMeter inside a long-lived process, so JMeter must never end the JVM itself.
            JMeterUtils.setProperty("jmeterengine.stopfail.system.exit", "false");
            JMeterUtils.setProperty("jmeterengine.force.system.exit", "false");
            JMeterUtils.setProperty("jmeterengine.remote.system.exit", "false");
            JMeterUtils.setProperty("server.exitaftertest", "false");
            home = dir;
            return home;
        } catch (IOException e) {
            throw new UncheckedIOException("could not prepare the JMeter home folder", e);
        }
    }
}
