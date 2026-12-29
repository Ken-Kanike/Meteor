package io.github.kenkanike.meteor.api.target;

import java.net.IDN;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Checks and normalises host names users submit for verification.
 */
final class Hostnames {

    private static final Pattern LABEL = Pattern.compile("^(?!-)[a-z0-9-]{1,63}(?<!-)$");
    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private Hostnames() {
    }

    /**
     * Returns the host in lower-case ASCII form.
     *
     * @param raw host as typed, without scheme, port or path
     * @return normalised host
     * @throws IllegalArgumentException when it isn't a public-looking host name
     */
    static String normalise(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("host must not be blank");
        }
        String host = raw.strip().toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.contains("/") || host.contains(":") || host.contains("@")) {
            throw new IllegalArgumentException("enter just the host name, such as api.example.com");
        }
        try {
            host = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("that is not a valid host name; it should look like api.example.com");
        }
        if (IPV4.matcher(host).matches()) {
            throw new IllegalArgumentException("use a host name, not an IP address");
        }
        if (host.length() > 253 || !host.contains(".")) {
            throw new IllegalArgumentException("enter a public host name, such as api.example.com");
        }
        for (String label : host.split("\\.")) {
            if (!LABEL.matcher(label).matches()) {
                throw new IllegalArgumentException("that is not a valid host name; it should look like api.example.com");
            }
        }
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal")) {
            throw new IllegalArgumentException("local host names can't be verified");
        }
        return host;
    }
}
