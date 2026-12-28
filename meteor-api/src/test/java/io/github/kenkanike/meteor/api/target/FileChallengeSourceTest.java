package io.github.kenkanike.meteor.api.target;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.api.net.PublicHostGuard;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FileChallengeSourceTest {

    @Test
    void neverConnectsToHostsThatPointAtPrivateAddresses() {
        PublicHostGuard guard = new PublicHostGuard(host -> new InetAddress[] {InetAddress.getByName("127.0.0.1")});
        FileChallengeSource source = new FileChallengeSource(guard);

        assertThat(source.read("sneaky.example.com")).isEmpty();
    }

    @Test
    void parsesAtMostFiveNonBlankLines() {
        byte[] body = "\n  meteor-verify=a  \n\nb\nc\nd\ne\nf\n".getBytes(StandardCharsets.UTF_8);

        assertThat(FileChallengeSource.parse(body)).containsExactly("meteor-verify=a", "b", "c", "d", "e");
    }
}
