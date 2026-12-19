package dev.jewzaam.agenthub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfigTest {
    @Test
    public void originKeepsSchemeHostAndPort() {
        assertEquals("https://h.example:8443", Config.origin(" https://h.example:8443/x?y "));
        assertEquals("https://h.example", Config.origin("https://h.example"));
    }

    @Test
    public void originRefusesPlainHttpAndJunk() {
        assertNull(Config.origin("http://h.example"));
        assertNull(Config.origin("not a url"));
        assertNull(Config.origin(""));
    }

    @Test
    public void sameOriginComparesSchemeHostAndPort() {
        assertTrue(Config.sameOrigin("https://H.example:8443/a", "https://h.example:8443"));
        assertFalse(Config.sameOrigin("https://h.example:9443/", "https://h.example:8443"));
        assertFalse(Config.sameOrigin("https://evil.example:8443/", "https://h.example:8443"));
    }
}
