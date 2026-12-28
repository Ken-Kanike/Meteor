package io.github.kenkanike.meteor.core.safety;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NetworkAddressesTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "100.64.0.1",
        "0.0.0.0", "224.0.0.1", "198.18.0.1", "192.0.0.8", "::1", "fe80::1", "fd00::1", "::ffff:10.0.0.1"
    })
    void privateLocalAndMetadataAddressesAreNotPublic(String ip) throws UnknownHostException {
        assertThat(NetworkAddresses.isPublic(InetAddress.getByName(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"93.184.216.34", "8.8.8.8", "2606:4700:4700::1111", "::ffff:8.8.8.8"})
    void internetAddressesArePublic(String ip) throws UnknownHostException {
        assertThat(NetworkAddresses.isPublic(InetAddress.getByName(ip))).isTrue();
    }
}
