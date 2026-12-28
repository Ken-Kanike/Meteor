package io.github.kenkanike.meteor.api.net;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PublicHostGuardTest {

    private static InetAddress ip(String text) throws UnknownHostException {
        return InetAddress.getByName(text);
    }

    private final Map<String, InetAddress[]> dns;
    private final PublicHostGuard guard;

    PublicHostGuardTest() throws UnknownHostException {
        dns = Map.of(
                "public.example.com", new InetAddress[] {ip("93.184.216.34")},
                "metadata.example.com", new InetAddress[] {ip("169.254.169.254")},
                "mixed.example.com", new InetAddress[] {ip("93.184.216.34"), ip("10.0.0.5")},
                "loopback.example.com", new InetAddress[] {ip("127.0.0.1")},
                "empty.example.com", new InetAddress[0]);
        guard = new PublicHostGuard(host -> {
            InetAddress[] found = dns.get(host);
            if (found == null) {
                throw new UnknownHostException(host);
            }
            return found;
        });
    }

    @Test
    void allowsHostsThatResolveOnlyToPublicAddresses() throws UnknownHostException {
        assertThat(guard.requirePublic("public.example.com")).containsExactly(ip("93.184.216.34"));
    }

    @Test
    void blocksMetadataLoopbackAndMixedAnswers() {
        for (String host : new String[] {"metadata.example.com", "loopback.example.com", "mixed.example.com"}) {
            assertThatThrownBy(() -> guard.requirePublic(host))
                    .isInstanceOf(PublicHostGuard.BlockedHostException.class)
                    .hasMessageContaining("private or local");
        }
    }

    @Test
    void blocksUnknownAndEmptyNames() {
        assertThatThrownBy(() -> guard.requirePublic("nowhere.example.com"))
                .isInstanceOf(PublicHostGuard.BlockedHostException.class);
        assertThatThrownBy(() -> guard.requirePublic("empty.example.com"))
                .isInstanceOf(PublicHostGuard.BlockedHostException.class);
    }
}
