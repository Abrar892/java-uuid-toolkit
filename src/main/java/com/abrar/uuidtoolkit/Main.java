package com.abrar.uuidtoolkit;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Command-line front end for the UUID toolkit.
 *
 * <pre>
 *   uuidtoolkit generate [-v 1|4|5|7] [--count N]
 *                        [--namespace dns|url|oid|x500|&lt;uuid&gt;] [--name NAME]
 *   uuidtoolkit inspect &lt;uuid&gt;... [--json]
 *   uuidtoolkit validate &lt;uuid&gt;... [--json]
 *   uuidtoolkit sort [&lt;uuid&gt;...] [--json]   (reads stdin when no UUIDs given)
 * </pre>
 *
 * Exit codes: 0 success, 1 usage error, 2 at least one UUID failed validation.
 * {@link #run(String[], PrintStream, PrintStream)} returns the exit code
 * instead of exiting, so tests can drive the CLI directly.
 */
public final class Main {

    private static final String USAGE = """
            uuidtoolkit — RFC 9562 UUID toolkit
            Usage:
              uuidtoolkit generate [-v 1|4|5|7] [--count N]
                             [--namespace dns|url|oid|x500|<uuid>] [--name NAME] [--json]
              uuidtoolkit inspect <uuid>... [--json]
              uuidtoolkit validate <uuid>... [--json]
              uuidtoolkit sort [<uuid>...] [--json]

            Commands:
              generate   Print new UUIDs (default: one version-4 UUID).
                         v5 needs --name and --namespace; v1/v4/v7 take --count.
              inspect    Show version, variant, timestamp and fields of each UUID.
              validate   Check each UUID; exit code 2 if any is invalid.
              sort       Sort UUIDs (lexicographic order = time order for v1/v7).
                         With no UUID arguments, reads one UUID per line from stdin.

            Options:
              --json     Machine-readable JSON output instead of human-readable text.
              --help     Show this help.
            """;

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        List<String> positional = new ArrayList<>();
        boolean json = false;
        String versionOpt = null;
        String countOpt = null;
        String namespaceOpt = null;
        String nameOpt = null;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--json" -> json = true;
                case "--help", "-h" -> {
                    out.print(USAGE);
                    return 0;
                }
                case "-v", "--version" -> {
                    if (++i >= args.length) {
                        return usageError(err, "--version needs a value (1, 4, 5 or 7)");
                    }
                    versionOpt = args[i];
                }
                case "--count" -> {
                    if (++i >= args.length) {
                        return usageError(err, "--count needs a value");
                    }
                    countOpt = args[i];
                }
                case "--namespace" -> {
                    if (++i >= args.length) {
                        return usageError(err, "--namespace needs a value");
                    }
                    namespaceOpt = args[i];
                }
                case "--name" -> {
                    if (++i >= args.length) {
                        return usageError(err, "--name needs a value");
                    }
                    nameOpt = args[i];
                }
                default -> {
                    if (arg.startsWith("-")) {
                        return usageError(err, "unknown option: " + arg);
                    }
                    positional.add(arg);
                }
            }
        }

        if (positional.isEmpty()) {
            err.print(USAGE);
            return 1;
        }
        String command = positional.get(0);
        List<String> operands = positional.subList(1, positional.size());
        return switch (command) {
            case "generate" -> generate(versionOpt, countOpt, namespaceOpt, nameOpt, json, out, err);
            case "inspect" -> inspect(operands, json, out, err);
            case "validate" -> validate(operands, json, out, err);
            case "sort" -> sort(operands, json, out, err);
            default -> usageError(err, "unknown command: " + command);
        };
    }

    private static int usageError(PrintStream err, String message) {
        err.println("error: " + message);
        err.print(USAGE);
        return 1;
    }

    // ---------------------------------------------------------------- generate

    private static int generate(String versionOpt, String countOpt, String namespaceOpt,
                                String nameOpt, boolean json, PrintStream out, PrintStream err) {
        int version = 4;
        if (versionOpt != null) {
            try {
                version = Integer.parseInt(versionOpt);
            } catch (NumberFormatException e) {
                err.println("error: --version must be 1, 4, 5 or 7, got '" + versionOpt + "'");
                return 1;
            }
            if (version != 1 && version != 4 && version != 5 && version != 7) {
                err.println("error: unsupported UUID version: " + version + " (supported: 1, 4, 5, 7)");
                return 1;
            }
        }
        int count = 1;
        if (countOpt != null) {
            try {
                count = Integer.parseInt(countOpt);
            } catch (NumberFormatException e) {
                err.println("error: --count must be a positive integer, got '" + countOpt + "'");
                return 1;
            }
            if (count < 1 || count > 10_000) {
                err.println("error: --count must be between 1 and 10000");
                return 1;
            }
        }
        if (version == 5) {
            if (nameOpt == null) {
                err.println("error: version 5 needs --name");
                return 1;
            }
            if (count != 1) {
                err.println("error: --count does not apply to version 5 (it is deterministic)");
                return 1;
            }
        } else if (nameOpt != null || namespaceOpt != null) {
            err.println("error: --name/--namespace only apply to version 5");
            return 1;
        }

        Uuid namespace = null;
        if (version == 5) {
            namespace = resolveNamespace(namespaceOpt, err);
            if (namespace == null) {
                return 1;
            }
        }

        List<Uuid> generated = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            generated.add(switch (version) {
                case 1 -> UuidGenerator.v1();
                case 5 -> UuidGenerator.v5(namespace, nameOpt);
                case 7 -> UuidGenerator.v7();
                default -> UuidGenerator.v4();
            });
        }
        if (json) {
            List<String> texts = generated.stream().map(Uuid::toString).toList();
            out.println(version == 5
                    ? Json.object(Json.fields("uuid", texts.get(0), "version", 5))
                    : Json.arrayOfStrings(texts));
        } else {
            generated.forEach(u -> out.println(u.toString()));
        }
        return 0;
    }

    private static Uuid resolveNamespace(String namespaceOpt, PrintStream err) {
        if (namespaceOpt == null) {
            return Uuid.NAMESPACE_DNS; // RFC 9562 default for name-based UUIDs
        }
        return switch (namespaceOpt.toLowerCase()) {
            case "dns" -> Uuid.NAMESPACE_DNS;
            case "url" -> Uuid.NAMESPACE_URL;
            case "oid" -> Uuid.NAMESPACE_OID;
            case "x500" -> Uuid.NAMESPACE_X500;
            default -> {
                try {
                    yield Uuid.parse(namespaceOpt);
                } catch (IllegalArgumentException e) {
                    err.println("error: --namespace must be dns, url, oid, x500 or a UUID: "
                            + e.getMessage());
                    yield null;
                }
            }
        };
    }

    // ----------------------------------------------------------------- inspect

    private static int inspect(List<String> operands, boolean json, PrintStream out, PrintStream err) {
        if (operands.isEmpty()) {
            err.println("error: inspect needs at least one UUID");
            return 1;
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (String text : operands) {
            Uuid uuid;
            try {
                uuid = Uuid.parse(text);
            } catch (IllegalArgumentException e) {
                err.println("error: '" + text + "' is not a valid UUID: " + e.getMessage());
                return 2;
            }
            results.add(inspectFields(uuid));
        }
        if (json) {
            out.println(results.size() == 1 ? Json.object(results.get(0)) : Json.arrayOfObjects(results));
        } else {
            for (Map<String, Object> fields : results) {
                printInspection(fields, out);
            }
        }
        return 0;
    }

    private static Map<String, Object> inspectFields(Uuid uuid) {
        Map<String, Object> fields = Json.fields(
                "uuid", uuid.toString(),
                "version", uuid.version(),
                "variant", uuid.variant().name(),
                "nil", uuid.isNil(),
                "max", uuid.isMax());
        uuid.timestamp().ifPresent(t -> fields.put("timestamp", t.toString()));
        uuid.clockSequence().ifPresent(c -> fields.put("clock_sequence", c));
        uuid.node().ifPresent(n -> fields.put("node", String.format("%012x", n)));
        uuid.randomA().ifPresent(r -> fields.put("random_a", r));
        return fields;
    }

    private static void printInspection(Map<String, Object> fields, PrintStream out) {
        out.println("UUID:      " + fields.get("uuid"));
        out.println("Version:   " + fields.get("version") + " (" + versionLabel((int) fields.get("version")) + ")");
        out.println("Variant:   " + ((Variant) Variant.valueOf((String) fields.get("variant"))).label());
        if (fields.containsKey("timestamp")) {
            out.println("Timestamp: " + fields.get("timestamp"));
        }
        if (fields.containsKey("clock_sequence")) {
            out.println("Clock seq: " + fields.get("clock_sequence"));
        }
        if (fields.containsKey("node")) {
            out.println("Node:      " + fields.get("node"));
        }
        if (fields.containsKey("random_a")) {
            out.println("Random A:  " + fields.get("random_a"));
        }
        out.println("Nil:       " + fields.get("nil"));
        out.println("Max:       " + fields.get("max"));
    }

    private static String versionLabel(int version) {
        return switch (version) {
            case 1 -> "Gregorian time-based";
            case 4 -> "random";
            case 5 -> "SHA-1 name-based";
            case 7 -> "Unix time-ordered";
            case 0 -> "nil / unversioned";
            default -> "unassigned";
        };
    }

    // ---------------------------------------------------------------- validate

    private static int validate(List<String> operands, boolean json, PrintStream out, PrintStream err) {
        if (operands.isEmpty()) {
            err.println("error: validate needs at least one UUID");
            return 1;
        }
        List<Map<String, Object>> results = new ArrayList<>();
        boolean allValid = true;
        for (String text : operands) {
            Map<String, Object> entry;
            try {
                Uuid uuid = Uuid.parse(text);
                entry = Json.fields("uuid", text, "valid", true,
                        "canonical", uuid.toString(),
                        "version", uuid.version(),
                        "variant", uuid.variant().name());
            } catch (IllegalArgumentException e) {
                allValid = false;
                entry = Json.fields("uuid", text, "valid", false, "error", e.getMessage());
            }
            results.add(entry);
        }
        if (json) {
            out.println(results.size() == 1 ? Json.object(results.get(0)) : Json.arrayOfObjects(results));
        } else {
            for (Map<String, Object> entry : results) {
                if ((boolean) entry.get("valid")) {
                    out.println(entry.get("uuid") + ": valid (version " + entry.get("version")
                            + ", " + entry.get("variant") + ")");
                } else {
                    out.println(entry.get("uuid") + ": INVALID — " + entry.get("error"));
                }
            }
        }
        return allValid ? 0 : 2;
    }

    // -------------------------------------------------------------------- sort

    private static int sort(List<String> operands, boolean json, PrintStream out, PrintStream err) {
        List<String> inputs = new ArrayList<>(operands);
        if (inputs.isEmpty()) {
            try {
                inputs = readStdinLines();
            } catch (IOException e) {
                err.println("error: could not read stdin: " + e.getMessage());
                return 1;
            }
        }
        if (inputs.isEmpty()) {
            err.println("error: sort needs at least one UUID (argument or stdin line)");
            return 1;
        }
        List<Uuid> uuids = new ArrayList<>();
        for (String text : inputs) {
            try {
                uuids.add(Uuid.parse(text));
            } catch (IllegalArgumentException e) {
                err.println("error: '" + text + "' is not a valid UUID: " + e.getMessage());
                return 2;
            }
        }
        uuids.sort((a, b) -> {
            // Unsigned comparison: a signed Long.compare would mis-order UUIDs
            // whose top bit is set, and lexicographic order is what makes
            // v1/v7 UUIDs sort in creation order.
            int cmp = Long.compareUnsigned(a.mostSignificantBits(), b.mostSignificantBits());
            return cmp != 0 ? cmp
                    : Long.compareUnsigned(a.leastSignificantBits(), b.leastSignificantBits());
        });
        if (json) {
            out.println(Json.arrayOfStrings(uuids.stream().map(Uuid::toString).toList()));
        } else {
            uuids.forEach(u -> out.println(u.toString()));
        }
        return 0;
    }

    private static List<String> readStdinLines() throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    lines.add(trimmed);
                }
            }
        }
        return lines;
    }
}
