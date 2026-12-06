package com.abrar.uuidtoolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for {@link UuidGenerator}: every version's bit layout and guarantees. */
class UuidGeneratorTest {

    @Test
    void v4SetsVersionAndVariantBits() {
        Random random = new Random(1234);
        for (int i = 0; i < 100; i++) {
            Uuid uuid = UuidGenerator.v4(random);
            assertEquals(4, uuid.version());
            assertEquals(Variant.RFC_9562, uuid.variant());
        }
    }

    @Test
    void v4GeneratesUniqueValues() {
        Set<Uuid> seen = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            assertTrue(seen.add(UuidGenerator.v4()), "duplicate v4 UUID generated");
        }
    }

    @Test
    void v5MatchesTheRfc9562TestVector() {
        // RFC 9562, section 6.5 test vector: namespace DNS, name "www.example.com".
        Uuid uuid = UuidGenerator.v5(Uuid.NAMESPACE_DNS, "www.example.com");
        assertEquals("2ed6657d-e927-568b-95e1-2665a8aea6a2", uuid.toString());
        assertEquals(5, uuid.version());
        assertEquals(Variant.RFC_9562, uuid.variant());
    }

    @Test
    void v5IsDeterministicAndSensitiveToBothInputs() {
        Uuid a = UuidGenerator.v5(Uuid.NAMESPACE_DNS, "www.example.com");
        Uuid b = UuidGenerator.v5(Uuid.NAMESPACE_DNS, "www.example.com");
        assertEquals(a, b);
        assertNotEquals(a, UuidGenerator.v5(Uuid.NAMESPACE_DNS, "www.example.org"));
        assertNotEquals(a, UuidGenerator.v5(Uuid.NAMESPACE_URL, "www.example.com"));
        assertNotEquals(a, UuidGenerator.v5(Uuid.NAMESPACE_DNS, ""));
    }

    @Test
    void v5NamespacesAreTheRfcStandardValues() {
        assertEquals("6ba7b810-9dad-11d1-80b4-00c04fd430c8", Uuid.NAMESPACE_DNS.toString());
        assertEquals("6ba7b811-9dad-11d1-80b4-00c04fd430c8", Uuid.NAMESPACE_URL.toString());
        assertEquals("6ba7b812-9dad-11d1-80b4-00c04fd430c8", Uuid.NAMESPACE_OID.toString());
        assertEquals("6ba7b814-9dad-11d1-80b4-00c04fd430c8", Uuid.NAMESPACE_X500.toString());
    }

    @Test
    void v1EncodesInstantClockSequenceAndNode() {
        Instant instant = Instant.parse("2024-02-29T12:34:56.789012300Z");
        Uuid uuid = UuidGenerator.v1(instant, 0x2AAA, 0xAABBCCDDEEFFL);
        assertEquals(1, uuid.version());
        assertEquals(Variant.RFC_9562, uuid.variant());
        assertEquals(instant, uuid.timestampV1().orElseThrow());
        assertEquals(0x2AAA, uuid.clockSequence().orElseThrow());
        assertEquals(0xAABBCCDDEEFFL, uuid.node().orElseThrow());
    }

    @Test
    void v1MasksOversizedClockSequenceAndNode() {
        Uuid uuid = UuidGenerator.v1(Instant.EPOCH, 0xFFFF, 0x1FFFFFFFFFFFFL);
        assertEquals(0x3FFF, uuid.clockSequence().orElseThrow());
        assertEquals(0xFFFFFFFFFFFFL, uuid.node().orElseThrow());
    }

    @Test
    void v1RandomNodeHasTheMulticastBitSet() {
        for (int i = 0; i < 50; i++) {
            Uuid uuid = UuidGenerator.v1();
            assertEquals(1, uuid.version());
            assertEquals(Variant.RFC_9562, uuid.variant());
            // Multicast bit: least-significant bit of the first node octet.
            assertTrue((uuid.node().orElseThrow() & 0x010000000000L) != 0);
        }
    }

    @Test
    void v7SortsInCreationOrder() {
        Instant earlier = Instant.parse("2026-12-06T06:00:00.000Z");
        Instant later = Instant.parse("2026-12-06T06:00:01.000Z");
        Random random = new Random(99);
        Uuid first = UuidGenerator.v7(earlier, random);
        Uuid second = UuidGenerator.v7(later, random);
        assertTrue(first.toString().compareTo(second.toString()) < 0,
                "v7 text order must follow time order");
        assertEquals(earlier, first.timestampV7().orElseThrow());
        assertEquals(later, second.timestampV7().orElseThrow());
    }

    @Test
    void v7SetsVersionAndVariantBits() {
        Random random = new Random(5);
        for (int i = 0; i < 100; i++) {
            Uuid uuid = UuidGenerator.v7(Instant.now(), random);
            assertEquals(7, uuid.version());
            assertEquals(Variant.RFC_9562, uuid.variant());
        }
    }

    @Test
    void v7GeneratesUniqueValues() {
        Set<Uuid> seen = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            assertTrue(seen.add(UuidGenerator.v7()), "duplicate v7 UUID generated");
        }
    }
}
