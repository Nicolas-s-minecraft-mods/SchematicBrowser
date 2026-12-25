package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AllowedHostsTest {
    private final AllowedHosts hosts = AllowedHosts.of(Set.of("Example.org"));

    @Test
    void allowsTheHostAndItsSubdomains() {
        assertTrue(hosts.allows(URI.create("https://example.org/a.litematic")));
        assertTrue(hosts.allows(URI.create("https://cdn.example.org/a.litematic")));
        assertTrue(hosts.allows(URI.create("https://EXAMPLE.org./a")));
    }

    @Test
    void refusesOtherHosts() {
        assertFalse(hosts.allows(URI.create("https://example.org.evil.com/a")));
        assertFalse(hosts.allows(URI.create("https://badexample.org/a")));
        assertFalse(hosts.allows(URI.create("https://evil.com/example.org")));
    }

    @Test
    void refusesHttpAndUserInformation() {
        assertFalse(hosts.allows(URI.create("http://example.org/a")));
        assertFalse(hosts.allows(URI.create("file:///etc/passwd")));
        assertFalse(hosts.allows(URI.create("https://user@example.org/a")));
    }
}
