package com.palermo.veripago;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateIntegrityTest {
    @Test
    public void acceptsOnlyFullSha256HexValues() {
        assertTrue(UpdateIntegrity.isSha256("a".repeat(64)));
        assertTrue(UpdateIntegrity.isSha256("A".repeat(64)));
        assertFalse(UpdateIntegrity.isSha256(null));
        assertFalse(UpdateIntegrity.isSha256(""));
        assertFalse(UpdateIntegrity.isSha256("a".repeat(63)));
        assertFalse(UpdateIntegrity.isSha256("g".repeat(64)));
    }

    @Test
    public void encodesDigestBytesAsLowercaseHex() {
        assertEquals("00a5ff", UpdateIntegrity.toHex(new byte[]{0, (byte) 0xa5, (byte) 0xff}));
    }
}
