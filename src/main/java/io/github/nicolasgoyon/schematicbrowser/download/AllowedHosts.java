package io.github.nicolasgoyon.schematicbrowser.download;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The hosts that the mod can download from.
 *
 * <p>A URI is allowed when its scheme is HTTPS, it has no user information, and its host is in the list or is a
 * subdomain of a host in the list.
 */
public final class AllowedHosts {
    private final Set<String> hosts;

    private AllowedHosts(Set<String> hosts) {
        this.hosts = hosts;
    }

    /** Makes a list of hosts. The case of the names is not important. */
    public static AllowedHosts of(Set<String> hosts) {
        return new AllowedHosts(hosts.stream().map(h -> h.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet()));
    }

    /** Gives the hosts of the list, in lowercase. */
    public Set<String> hosts() {
        return hosts;
    }

    /** Tells if the mod can download from this URI. */
    public boolean allows(URI uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null) {
            return false;
        }
        String host = uri.getHost();
        if (host == null) {
            return false;
        }
        String clean = host.toLowerCase(Locale.ROOT);
        if (clean.endsWith(".")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        for (String allowed : hosts) {
            if (clean.equals(allowed) || clean.endsWith("." + allowed)) {
                return true;
            }
        }
        return false;
    }
}
