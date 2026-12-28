package io.github.kenkanike.meteor.api.net;

import io.github.kenkanike.meteor.core.safety.NetworkAddresses;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Makes sure a host name points only at public internet addresses before the api connects to it.
 *
 * <p>This stops anyone using Meteor's ownership checks to reach private networks, the api's own machine or cloud
 * metadata services. Every address the name resolves to must be public, so a name that mixes public and private
 * answers is refused too. The JVM caches the lookup, so the connection that follows uses the addresses checked here.
 */
@Component
public class PublicHostGuard {

    private final Resolver resolver;

    @Autowired
    public PublicHostGuard() {
        this(InetAddress::getAllByName);
    }

    public PublicHostGuard(Resolver resolver) {
        this.resolver = resolver;
    }

    /**
     * Resolves a host and checks every address.
     *
     * @param host host name
     * @return the addresses, all public
     * @throws BlockedHostException when the host can't be resolved or any address isn't public
     */
    public List<InetAddress> requirePublic(String host) {
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException e) {
            throw new BlockedHostException(host + " could not be resolved");
        }
        if (addresses.length == 0) {
            throw new BlockedHostException(host + " has no addresses");
        }
        for (InetAddress address : addresses) {
            if (!NetworkAddresses.isPublic(address)) {
                throw new BlockedHostException(host + " points at a private or local address");
            }
        }
        return Arrays.asList(addresses);
    }

    /** Looks up the addresses of a host name. */
    @FunctionalInterface
    public interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    /** Thrown when a host must not be contacted. */
    public static class BlockedHostException extends RuntimeException {
        public BlockedHostException(String message) {
            super(message);
        }
    }
}
