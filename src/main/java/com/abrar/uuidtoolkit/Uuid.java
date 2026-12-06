package com.abrar.uuidtoolkit;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable RFC 9562 UUID: 128 bits stored as two {@code long}s.
 *
 * <p>Parsing accepts the canonical text form ({@code 8-4-4-4-12} hex), the same
 * form in upper case, wrapped in {@code {braces}}, or prefixed with
 * {@code urn:uuid:}. Anything else is rejected with an
 * {@link IllegalArgumentException} that says exactly what was wrong, so the
 * CLI can report it instead of crashing.
 *
 * <p>The class deliberately avoids {@link java.util.UUID}: that type cannot
 * tell a version-1 timestamp from a version-7 timestamp, cannot expose the
 * clock sequence or node, and silently accepts UUIDs whose variant bits are
 * nonsense. Every field here is decoded by hand from the two longs, which is
 * the whole point of the tool.
 */
public final class Uuid {

    /** Number of 100-ns intervals between 1582-10-15 (UUID epoch) and 1970-01-01. */
    static final long GREGORIAN_EPOCH_OFFSET_100NS = 122192928000000000L;

    public static final Uuid NIL = new Uuid(0L, 0L);
    public static final Uuid MAX = new Uuid(-1L, -1L);

    /** Standard namespace for names in the Domain Name System (RFC 9562, appendix C). */
    public static final Uuid NAMESPACE_DNS =
            Uuid.parse("6ba7b810-9dad-11d1-80b4-00c04fd430c8");
    /** Standard namespace for Uniform Resource Locators. */
    public static final Uuid NAMESPACE_URL =
            Uuid.parse("6ba7b811-9dad-11d1-80b4-00c04fd430c8");
    /** Standard namespace for ISO Object Identifiers. */
    public static final Uuid NAMESPACE_OID =
            Uuid.parse("6ba7b812-9dad-11d1-80b4-00c04fd430c8");
    /** Standard namespace for X.500 Distinguished Names. */
    public static final Uuid NAMESPACE_X500 =
            Uuid.parse("6ba7b814-9dad-11d1-80b4-00c04fd430c8");

    private final long mostSignificantBits;
    private final long leastSignificantBits;

    public Uuid(long mostSignificantBits, long leastSignificantBits) {
        this.mostSignificantBits = mostSignificantBits;
        this.leastSignificantBits = leastSignificantBits;
    }

    public long mostSignificantBits() {
        return mostSignificantBits;
    }

    public long leastSignificantBits() {
        return leastSignificantBits;
    }

    /**
     * Parses a UUID from text. Accepts canonical, upper-case, braced and
     * {@code urn:uuid:} forms.
     *
     * @throws IllegalArgumentException if the text is not a UUID in any accepted form
     */
    public static Uuid parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("UUID text must not be null");
        }
        String s = text.trim();
        if (s.regionMatches(true, 0, "urn:uuid:", 0, 9)) {
            s = s.substring(9);
        }
        if (s.length() >= 2 && s.charAt(0) == '{' && s.charAt(s.length() - 1) == '}') {
            s = s.substring(1, s.length() - 1);
        }
        if (s.length() != 36) {
            throw new IllegalArgumentException(
                    "UUID must be 36 characters (8-4-4-4-12 hex digits), got " + s.length());
        }
        if (s.charAt(8) != '-' || s.charAt(13) != '-' || s.charAt(18) != '-' || s.charAt(23) != '-') {
            throw new IllegalArgumentException(
                    "UUID hyphens must be at positions 9, 14, 19 and 24 (1-based)");
        }
        long msb = 0L;
        long lsb = 0L;
        int[] hexPositions = {0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 17,
                19, 20, 21, 22, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35};
        for (int i = 0; i < hexPositions.length; i++) {
            int digit = hexValue(s.charAt(hexPositions[i]));
            if (digit < 0) {
                throw new IllegalArgumentException(
                        "invalid hex digit '" + s.charAt(hexPositions[i])
                                + "' at position " + (hexPositions[i] + 1));
            }
            if (i < 16) {
                msb = (msb << 4) | digit;
            } else {
                lsb = (lsb << 4) | digit;
            }
        }
        return new Uuid(msb, lsb);
    }

    private static int hexValue(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }

    /** Builds a UUID from its 16 raw bytes, most-significant byte first. */
    public static Uuid fromBytes(byte[] bytes) {
        if (bytes == null || bytes.length != 16) {
            throw new IllegalArgumentException("UUID needs exactly 16 bytes");
        }
        long msb = 0L;
        long lsb = 0L;
        for (int i = 0; i < 8; i++) {
            msb = (msb << 8) | (bytes[i] & 0xFFL);
        }
        for (int i = 8; i < 16; i++) {
            lsb = (lsb << 8) | (bytes[i] & 0xFFL);
        }
        return new Uuid(msb, lsb);
    }

    /** The 16 raw bytes, most-significant byte first. */
    public byte[] toBytes() {
        byte[] bytes = new byte[16];
        for (int i = 0; i < 8; i++) {
            bytes[i] = (byte) (mostSignificantBits >>> (56 - 8 * i));
        }
        for (int i = 0; i < 8; i++) {
            bytes[8 + i] = (byte) (leastSignificantBits >>> (56 - 8 * i));
        }
        return bytes;
    }

    /** The version nibble (bits 48-51 of the most-significant long), 0-15. */
    public int version() {
        return (int) ((mostSignificantBits >> 12) & 0xF);
    }

    /** The variant, decoded from the top bits of the least-significant long. */
    public Variant variant() {
        int top = (int) (leastSignificantBits >>> 61) & 0b111;
        if (top < 0b100) {
            return Variant.NCS;
        }
        if (top < 0b110) {
            return Variant.RFC_9562;
        }
        if (top == 0b110) {
            return Variant.MICROSOFT;
        }
        return Variant.FUTURE;
    }

    public boolean isNil() {
        return mostSignificantBits == 0L && leastSignificantBits == 0L;
    }

    public boolean isMax() {
        return mostSignificantBits == -1L && leastSignificantBits == -1L;
    }

    /**
     * The timestamp of a version-1 UUID: 100-ns intervals since 1582-10-15,
     * converted to an {@link Instant}. Empty for any other version.
     */
    public Optional<Instant> timestampV1() {
        if (version() != 1) {
            return Optional.empty();
        }
        long timestamp100ns = ((mostSignificantBits >>> 32) & 0xFFFFFFFFL)
                | (((mostSignificantBits >>> 16) & 0xFFFFL) << 32)
                | ((mostSignificantBits & 0x0FFFL) << 48);
        long unix100ns = timestamp100ns - GREGORIAN_EPOCH_OFFSET_100NS;
        long millis = Math.floorDiv(unix100ns, 10_000L);
        int nanosWithinMilli = (int) (Math.floorMod(unix100ns, 10_000L) * 100L);
        return Optional.of(Instant.ofEpochMilli(millis).plusNanos(nanosWithinMilli));
    }

    /**
     * The timestamp of a version-7 UUID: Unix epoch milliseconds stored in
     * the top 48 bits. Empty for any other version.
     */
    public Optional<Instant> timestampV7() {
        if (version() != 7) {
            return Optional.empty();
        }
        return Optional.of(Instant.ofEpochMilli(mostSignificantBits >>> 16));
    }

    /** The timestamp for version 1 or 7, empty for other versions. */
    public Optional<Instant> timestamp() {
        return version() == 1 ? timestampV1() : timestampV7();
    }

    /**
     * The 14-bit clock sequence of a version-1 UUID, used to disambiguate
     * IDs generated within the same 100-ns tick or after a clock step back.
     * Empty for any other version.
     */
    public Optional<Integer> clockSequence() {
        if (version() != 1) {
            return Optional.empty();
        }
        return Optional.of((int) ((leastSignificantBits >>> 48) & 0x3FFFL));
    }

    /** The 48-bit node identifier of a version-1 UUID. Empty for other versions. */
    public Optional<Long> node() {
        if (version() != 1) {
            return Optional.empty();
        }
        return Optional.of(leastSignificantBits & 0xFFFFFFFFFFFFL);
    }

    /** The 12 random bits after the version nibble of a version-7 UUID. */
    public Optional<Integer> randomA() {
        if (version() != 7) {
            return Optional.empty();
        }
        return Optional.of((int) (mostSignificantBits & 0xFFFL));
    }

    /** Canonical lower-case text form, {@code 8-4-4-4-12} hex digits. */
    @Override
    public String toString() {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[36];
        int[] nibbleShift = new int[32];
        for (int i = 0; i < 16; i++) {
            nibbleShift[i] = 60 - 4 * i;
        }
        for (int i = 0; i < 16; i++) {
            nibbleShift[16 + i] = 60 - 4 * i;
        }
        int[] positions = {0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 17,
                19, 20, 21, 22, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35};
        out[8] = '-';
        out[13] = '-';
        out[18] = '-';
        out[23] = '-';
        for (int i = 0; i < 32; i++) {
            long bits = i < 16 ? mostSignificantBits : leastSignificantBits;
            out[positions[i]] = hex[(int) ((bits >>> nibbleShift[i]) & 0xF)];
        }
        return new String(out);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Uuid other)) {
            return false;
        }
        return mostSignificantBits == other.mostSignificantBits
                && leastSignificantBits == other.leastSignificantBits;
    }

    @Override
    public int hashCode() {
        return Objects.hash(mostSignificantBits, leastSignificantBits);
    }
}
