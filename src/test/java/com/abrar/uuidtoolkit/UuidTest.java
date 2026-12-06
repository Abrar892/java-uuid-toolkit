package com.abrar.uuidtoolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Tests for {@link Uuid}: parsing, fields, and timestamp decoding. */
class UuidTest {

    @Test
    void parsesCanonicalForm() {
        Uuid uuid = Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals("2ed6657d-e927-568b-95e1-2665a8aea6a2", uuid.toString());
        assertEquals(5, uuid.version());
        assertEquals(Variant.RFC_9562, uuid.variant());
    }

    @Test
    void parsesUpperCaseBracedAndUrnForms() {
        Uuid expected = Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals(expected, Uuid.parse("2ED6657D-E927-568B-95E1-2665A8AEA6A2"));
        assertEquals(expected, Uuid.parse("{2ed6657d-e927-568b-95e1-2665a8aea6a2}"));
        assertEquals(expected, Uuid.parse("urn:uuid:2ed6657d-e927-568b-95e1-2665a8aea6a2"));
        assertEquals(expected, Uuid.parse("URN:UUID:2ED6657D-E927-568B-95E1-2665A8AEA6A2"));
    }

    @Test
    void rejectsNullEmptyAndWrongLength() {
        assertThrows(IllegalArgumentException.class, () -> Uuid.parse(null));
        assertThrows(IllegalArgumentException.class, () -> Uuid.parse(""));
        assertThrows(IllegalArgumentException.class,
                () -> Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a"));
        assertThrows(IllegalArgumentException.class,
                () -> Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a22"));
    }

    @Test
    void rejectsMisplacedHyphensAndBadHex() {
        assertThrows(IllegalArgumentException.class,
                () -> Uuid.parse("2ed6657de927-568b-95e1-2665a8aea6a2"));
        assertThrows(IllegalArgumentException.class,
                () -> Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6ag"));
        assertThrows(IllegalArgumentException.class,
                () -> Uuid.parse("2ed6657d_e927_568b_95e1_2665a8aea6a2"));
    }

    @Test
    void nilAndMaxAreRecognised() {
        assertTrue(Uuid.NIL.isNil());
        assertFalse(Uuid.NIL.isMax());
        assertEquals("00000000-0000-0000-0000-000000000000", Uuid.NIL.toString());
        assertEquals(0, Uuid.NIL.version());
        assertEquals(Variant.NCS, Uuid.NIL.variant());

        assertTrue(Uuid.MAX.isMax());
        assertFalse(Uuid.MAX.isNil());
        assertEquals("ffffffff-ffff-ffff-ffff-ffffffffffff", Uuid.MAX.toString());
        assertEquals(15, Uuid.MAX.version());
        assertEquals(Variant.FUTURE, Uuid.MAX.variant());
    }

    @Test
    void variantDecodingCoversAllFourFamilies() {
        // Top octet of the LSB field: 0x00 -> NCS, 0x80 -> RFC, 0xC0 -> Microsoft, 0xE0 -> future.
        assertEquals(Variant.NCS, new Uuid(0L, 0x0000000000000000L).variant());
        assertEquals(Variant.NCS, new Uuid(0L, 0x3FFFFFFFFFFFFFFFL).variant());
        assertEquals(Variant.RFC_9562, new Uuid(0L, 0x8000000000000000L).variant());
        assertEquals(Variant.RFC_9562, new Uuid(0L, 0xBFFFFFFFFFFFFFFFL).variant());
        assertEquals(Variant.MICROSOFT, new Uuid(0L, 0xC000000000000000L).variant());
        assertEquals(Variant.MICROSOFT, new Uuid(0L, 0xDFFFFFFFFFFFFFFFL).variant());
        assertEquals(Variant.FUTURE, new Uuid(0L, 0xE000000000000000L).variant());
        assertEquals(Variant.FUTURE, new Uuid(0L, 0xFFFFFFFFFFFFFFFFL).variant());
    }

    @Test
    void versionIsTheNibbleAtBitTwelve() {
        for (int version = 0; version <= 15; version++) {
            Uuid uuid = new Uuid((long) version << 12, 0x8000000000000000L);
            assertEquals(version, uuid.version());
        }
    }

    @Test
    void bytesRoundTrip() {
        Uuid uuid = Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals(uuid, Uuid.fromBytes(uuid.toBytes()));
        assertThrows(IllegalArgumentException.class, () -> Uuid.fromBytes(new byte[15]));
        assertThrows(IllegalArgumentException.class, () -> Uuid.fromBytes(null));
    }

    @Test
    void equalsAndHashCodeFollowTheBits() {
        Uuid a = Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a2");
        Uuid b = Uuid.parse("2ED6657D-E927-568B-95E1-2665A8AEA6A2");
        Uuid c = Uuid.parse("2ed6657d-e927-568b-95e1-2665a8aea6a3");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, "2ed6657d-e927-568b-95e1-2665a8aea6a2");
    }

    @Test
    void v1TimestampRoundTripsThroughGeneration() {
        Instant instant = Instant.parse("2026-12-06T06:00:00.123456700Z");
        Uuid uuid = UuidGenerator.v1(instant, 0x1234, 0x001122334455L);
        assertEquals(1, uuid.version());
        assertEquals(Variant.RFC_9562, uuid.variant());
        Optional<Instant> decoded = uuid.timestampV1();
        assertTrue(decoded.isPresent());
        assertEquals(instant, decoded.get());
        assertEquals(Optional.of(0x1234), uuid.clockSequence());
        assertEquals(Optional.of(0x001122334455L), uuid.node());
    }

    @Test
    void v1TimestampHandlesTheUnixEpoch() {
        Uuid uuid = UuidGenerator.v1(Instant.EPOCH, 0, 0L);
        assertEquals(Optional.of(Instant.EPOCH), uuid.timestampV1());
    }

    @Test
    void v7TimestampRoundTripsThroughGeneration() {
        Instant instant = Instant.parse("2026-12-06T06:00:00.123Z");
        Uuid uuid = UuidGenerator.v7(instant, new java.util.Random(42));
        assertEquals(7, uuid.version());
        assertEquals(Variant.RFC_9562, uuid.variant());
        assertEquals(Optional.of(instant), uuid.timestampV7());
        assertTrue(uuid.randomA().isPresent());
    }

    @Test
    void timestampIsEmptyForNonTimeBasedVersions() {
        Uuid v4 = UuidGenerator.v4(new java.util.Random(7));
        assertTrue(v4.timestamp().isEmpty());
        assertTrue(v4.timestampV1().isEmpty());
        assertTrue(v4.timestampV7().isEmpty());
        assertTrue(v4.clockSequence().isEmpty());
        assertTrue(v4.node().isEmpty());
        assertFalse(v4.randomA().isPresent());
    }
}
