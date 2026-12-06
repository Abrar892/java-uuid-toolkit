package com.abrar.uuidtoolkit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Random;

/**
 * Generates RFC 9562 UUIDs. Every method that takes randomness or a clock as
 * an argument exists so tests can pin them down; the no-argument overloads
 * use {@link SecureRandom} and the system clock.
 *
 * <p>Versions supported:
 * <ul>
 *   <li>v1 — Gregorian time-based: 60-bit 100-ns timestamp since 1582-10-15,
 *       14-bit clock sequence, 48-bit node.</li>
 *   <li>v4 — 122 random bits.</li>
 *   <li>v5 — SHA-1 of a namespace UUID plus a name, deterministic.</li>
 *   <li>v7 — Unix-millisecond time-ordered: 48-bit epoch millis, 12 random
 *       bits, 62 random bits. Sorts in creation order as plain text.</li>
 * </ul>
 */
public final class UuidGenerator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private UuidGenerator() {
    }

    /** Version 1 from an explicit instant, clock sequence and node. */
    public static Uuid v1(Instant instant, int clockSequence, long node) {
        long timestamp100ns = instant.toEpochMilli() * 10_000L
                + (instant.getNano() % 1_000_000) / 100
                + Uuid.GREGORIAN_EPOCH_OFFSET_100NS;
        long timeLow = timestamp100ns & 0xFFFFFFFFL;
        long timeMid = (timestamp100ns >>> 32) & 0xFFFFL;
        long timeHi = (timestamp100ns >>> 48) & 0x0FFFL;
        long msb = (timeLow << 32) | (timeMid << 16) | 0x1000L | timeHi;
        // Variant 10x in the top two bits, clock sequence in the low 14 bits.
        long lsb = 0x8000000000000000L
                | ((long) (clockSequence & 0x3FFF) << 48)
                | (node & 0xFFFFFFFFFFFFL);
        return new Uuid(msb, lsb);
    }

    /** Version 1 for "now": random clock sequence, random node with the multicast bit set. */
    public static Uuid v1() {
        int clockSequence = SECURE_RANDOM.nextInt(1 << 14);
        // RFC 9562, section 6.1: a random node must have the multicast bit set
        // so it can never collide with a real MAC address.
        long node = (SECURE_RANDOM.nextLong() & 0xFFFFFFFFFFFFL) | 0x010000000000L;
        return v1(Instant.now(), clockSequence, node);
    }

    /** Version 4 from the given source of randomness. */
    public static Uuid v4(Random random) {
        long msb = random.nextLong();
        long lsb = random.nextLong();
        msb = (msb & 0xFFFFFFFFFFFF0FFFL) | 0x0000000000004000L; // version 4
        lsb = (lsb & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L; // variant 10x
        return new Uuid(msb, lsb);
    }

    /** Version 4 from a cryptographically strong random source. */
    public static Uuid v4() {
        return v4(SECURE_RANDOM);
    }

    /**
     * Version 5: SHA-1 of the namespace UUID's bytes followed by the name's
     * UTF-8 bytes, with version and variant bits stamped in. Deterministic —
     * the same namespace and name always produce the same UUID.
     */
    public static Uuid v5(Uuid namespace, String name) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(namespace.toBytes());
            sha1.update(name.getBytes(StandardCharsets.UTF_8));
            byte[] digest = sha1.digest();
            digest[6] = (byte) ((digest[6] & 0x0F) | 0x50); // version 5
            digest[8] = (byte) ((digest[8] & 0x3F) | 0x80); // variant 10x
            byte[] bytes = new byte[16];
            System.arraycopy(digest, 0, bytes, 0, 16);
            return Uuid.fromBytes(bytes);
        } catch (NoSuchAlgorithmException e) {
            // SHA-1 is mandatory in every JDK; reaching this is a broken runtime.
            throw new IllegalStateException("SHA-1 is not available in this JDK", e);
        }
    }

    /** Version 7 for an explicit instant, with randomness from the given source. */
    public static Uuid v7(Instant instant, Random random) {
        long unixMillis = instant.toEpochMilli();
        long randA = random.nextInt(1 << 12);
        long randB = random.nextLong() & 0x3FFFFFFFFFFFFFFFL; // 62 bits
        long msb = (unixMillis << 16) | 0x7000L | randA;
        long lsb = 0x8000000000000000L | randB; // variant 10x
        return new Uuid(msb, lsb);
    }

    /** Version 7 for "now" with a cryptographically strong random source. */
    public static Uuid v7() {
        return v7(Instant.now(), SECURE_RANDOM);
    }
}
