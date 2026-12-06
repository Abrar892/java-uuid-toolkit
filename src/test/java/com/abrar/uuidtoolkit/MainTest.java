package com.abrar.uuidtoolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** End-to-end tests for the CLI, driving {@link Main#run} with captured streams. */
class MainTest {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private record Result(int exitCode, String out, String err) {
    }

    private Result run(String... args) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        int code = Main.run(args,
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8));
        return new Result(code,
                outBytes.toString(StandardCharsets.UTF_8),
                errBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void helpExitsZero() {
        Result result = run("--help");
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("uuidtoolkit"));
    }

    @Test
    void noArgumentsIsAUsageError() {
        Result result = run();
        assertEquals(1, result.exitCode());
        assertTrue(result.err().contains("Usage"));
    }

    @Test
    void unknownCommandIsAUsageError() {
        Result result = run("frobnicate");
        assertEquals(1, result.exitCode());
        assertTrue(result.err().contains("unknown command"));
    }

    @Test
    void unknownOptionIsAUsageError() {
        Result result = run("generate", "--bogus");
        assertEquals(1, result.exitCode());
        assertTrue(result.err().contains("unknown option"));
    }

    @Test
    void generateDefaultsToOneVersion4Uuid() {
        Result result = run("generate");
        assertEquals(0, result.exitCode());
        String line = result.out().strip();
        assertTrue(UUID_PATTERN.matcher(line).matches(), "not a UUID: " + line);
        assertEquals(4, Uuid.parse(line).version());
    }

    @Test
    void generateCountPrintsThatManyUuids() {
        Result result = run("generate", "--count", "5");
        assertEquals(0, result.exitCode());
        assertEquals(5, result.out().strip().split("\\R").length);
    }

    @Test
    void generateRejectsBadCountAndVersion() {
        assertEquals(1, run("generate", "--count", "0").exitCode());
        assertEquals(1, run("generate", "--count", "abc").exitCode());
        assertEquals(1, run("generate", "-v", "3").exitCode());
        assertEquals(1, run("generate", "-v", "6").exitCode());
    }

    @Test
    void generateV5MatchesTheRfcTestVector() {
        Result result = run("generate", "-v", "5", "--namespace", "dns", "--name", "www.example.com");
        assertEquals(0, result.exitCode());
        assertEquals("2ed6657d-e927-568b-95e1-2665a8aea6a2", result.out().strip());
    }

    @Test
    void generateV5NeedsAName() {
        assertEquals(1, run("generate", "-v", "5").exitCode());
        assertEquals(1, run("generate", "-v", "5", "--name", "x", "--count", "2").exitCode());
        assertEquals(1, run("generate", "-v", "5", "--name", "x", "--namespace", "nope").exitCode());
    }

    @Test
    void generateV1AndV7ProduceTheRightVersions() {
        assertEquals(1, Uuid.parse(run("generate", "-v", "1").out().strip()).version());
        assertEquals(7, Uuid.parse(run("generate", "-v", "7").out().strip()).version());
    }

    @Test
    void generateJsonOutputIsAnArray() {
        Result result = run("generate", "--count", "2", "--json");
        assertEquals(0, result.exitCode());
        assertTrue(result.out().strip().startsWith("["));
        assertTrue(result.out().strip().endsWith("]"));
    }

    @Test
    void inspectShowsVersionVariantAndTimestamp() {
        Result result = run("inspect", "2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Version:   5"));
        assertTrue(result.out().contains("RFC 9562"));
        assertTrue(result.out().contains("Nil:       false"));
    }

    @Test
    void inspectV7ShowsItsTimestamp() {
        Result generated = run("generate", "-v", "7");
        Result result = run("inspect", generated.out().strip());
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Version:   7"));
        assertTrue(result.out().contains("Timestamp: 2026-12-06"));
    }

    @Test
    void inspectRejectsInvalidUuidWithExitCode2() {
        Result result = run("inspect", "not-a-uuid");
        assertEquals(2, result.exitCode());
        assertTrue(result.err().contains("not a valid UUID"));
    }

    @Test
    void inspectJsonOutputHasTheExpectedFields() {
        Result result = run("inspect", "2ed6657d-e927-568b-95e1-2665a8aea6a2", "--json");
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("\"version\":5"));
        assertTrue(result.out().contains("\"variant\":\"RFC_9562\""));
        assertTrue(result.out().contains("\"nil\":false"));
    }

    @Test
    void validateAcceptsValidAndRejectsInvalid() {
        Result ok = run("validate", "2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals(0, ok.exitCode());
        assertTrue(ok.out().contains("valid (version 5"));

        Result bad = run("validate", "2ed6657d-e927-568b-95e1-2665a8aea6a2", "junk");
        assertEquals(2, bad.exitCode());
        assertTrue(bad.out().contains("junk: INVALID"));
    }

    @Test
    void validateJsonReportsPerUuidValidity() {
        Result result = run("validate", "2ed6657d-e927-568b-95e1-2665a8aea6a2", "junk", "--json");
        assertEquals(2, result.exitCode());
        assertTrue(result.out().contains("\"valid\":true"));
        assertTrue(result.out().contains("\"valid\":false"));
        assertTrue(result.out().contains("\"error\""));
    }

    @Test
    void sortOrdersUuidsLexicographically() {
        Result result = run("sort",
                "ffffffff-ffff-ffff-ffff-ffffffffffff",
                "00000000-0000-0000-0000-000000000000",
                "2ed6657d-e927-568b-95e1-2665a8aea6a2");
        assertEquals(0, result.exitCode());
        String[] lines = result.out().strip().split("\\R");
        assertEquals("00000000-0000-0000-0000-000000000000", lines[0]);
        assertEquals("2ed6657d-e927-568b-95e1-2665a8aea6a2", lines[1]);
        assertEquals("ffffffff-ffff-ffff-ffff-ffffffffffff", lines[2]);
    }

    @Test
    void sortHandlesTopBitSetUuidsAsUnsigned() {
        // 0x8... sorts after 0x7... lexicographically; a signed long compare would flip them.
        Result result = run("sort",
                "80000000-0000-4000-8000-000000000000",
                "70000000-0000-4000-8000-000000000000");
        assertEquals(0, result.exitCode());
        String[] lines = result.out().strip().split("\\R");
        assertEquals("70000000-0000-4000-8000-000000000000", lines[0]);
        assertEquals("80000000-0000-4000-8000-000000000000", lines[1]);
    }

    @Test
    void sortRejectsInvalidUuidWithExitCode2() {
        assertEquals(2, run("sort", "junk").exitCode());
    }

    @Test
    void validateWithNoOperandsIsAUsageError() {
        assertEquals(1, run("validate").exitCode());
        assertEquals(1, run("inspect").exitCode());
    }
}
