package io.github.kenkanike.meteor.api.target;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import org.springframework.stereotype.Component;

/**
 * Reads TXT records at {@code _meteor-challenge.<host>} through the JDK's DNS provider.
 */
@Component
public class DnsChallengeSource implements ChallengeSource {

    /** Name prefix of the TXT record users add. */
    public static final String RECORD_PREFIX = "_meteor-challenge.";

    @Override
    public VerificationMethod method() {
        return VerificationMethod.DNS;
    }

    @Override
    public List<String> read(String host) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        env.put("com.sun.jndi.dns.timeout.initial", "2000");
        env.put("com.sun.jndi.dns.timeout.retries", "2");
        List<String> values = new ArrayList<>();
        DirContext context = null;
        try {
            context = new InitialDirContext(env);
            Attributes attributes = context.getAttributes(RECORD_PREFIX + host, new String[] {"TXT"});
            Attribute txt = attributes.get("TXT");
            if (txt != null) {
                NamingEnumeration<?> all = txt.getAll();
                while (all.hasMore()) {
                    values.add(unquote(String.valueOf(all.next())));
                }
            }
        } catch (NamingException e) {
            return List.of();
        } finally {
            if (context != null) {
                try {
                    context.close();
                } catch (NamingException ignored) {
                    // nothing to clean up
                }
            }
        }
        return values;
    }

    static String unquote(String value) {
        String v = value.strip();
        if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) {
            v = v.substring(1, v.length() - 1).replace("\" \"", "");
        }
        return v;
    }
}
