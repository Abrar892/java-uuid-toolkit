# uuid-toolkit

A zero-dependency Java CLI for working with RFC 9562 UUIDs: generate version 1,
4, 5 and 7 UUIDs, inspect any UUID's version/variant/timestamp, validate
batches of UUIDs, and sort them (lexicographic order is creation order for
v1 and v7). Everything is decoded by hand from the 128 bits — no
`java.util.UUID`, which cannot tell a v1 timestamp from a v7 timestamp, expose
a clock sequence, or validate variant bits.

## Why this exists

UUIDs look opaque, but every field is specified: the version nibble, the
variant bits, the 60-bit Gregorian timestamp in v1, the 48-bit Unix-millis
timestamp in v7, the SHA-1 name hash in v5. This tool makes those fields
visible, which is what you need when debugging duplicate IDs, checking
whether a batch of keys is time-ordered, or verifying that a name-based UUID
matches the RFC test vector.

## Design decisions

- **Hand-rolled parsing and bit layout.** The UUID is stored as two `long`s
  and every field is masked out explicitly. That is the whole point of the
  tool, and it keeps the test suite honest: the RFC 9562 v5 test vector
  (`dns` + `www.example.com` → `2ed6657d-e927-568b-95e1-2665a8aea6a2`) is
  asserted, not assumed.
- **Unsigned sorting.** UUID text order is unsigned byte order. Sorting with
  Java's signed `long` comparison would put every UUID starting `8`–`f`
  before those starting `0`–`7`, so the comparator uses
  `Long.compareUnsigned` on both halves.
- **Testable CLI.** `Main.run(...)` returns an exit code and writes to
  injected streams instead of calling `System.exit`, so the CLI itself is
  covered by the same JUnit suite as the library code.
- **Zero dependencies.** The only build requirement is a JDK 17+ and the
  JUnit 5 console-standalone jar for tests. No Maven, no Gradle.

## Usage

Build an executable jar:

```sh
./build.sh
java -jar out/uuidtoolkit.jar generate
```

Generate UUIDs:

```sh
uuidtoolkit generate                    # one random v4 UUID
uuidtoolkit generate -v 1               # time-based (Gregorian epoch)
uuidtoolkit generate -v 7 --count 5     # time-ordered, sortable
uuidtoolkit generate -v 5 --namespace dns --name www.example.com
uuidtoolkit generate --count 3 --json   # ["...", "...", "..."]
```

Inspect, validate, sort:

```sh
uuidtoolkit inspect 2ed6657d-e927-568b-95e1-2665a8aea6a2
uuidtoolkit inspect <uuid> --json
uuidtoolkit validate <uuid>...          # exit code 2 if any is invalid
uuidtoolkit sort <uuid>...              # or pipe UUIDs on stdin, one per line
```

`inspect` accepts canonical, upper-case, `{braced}` and `urn:uuid:` forms.
`validate` reports each UUID's version and variant, or the exact reason it
was rejected. Exit codes: `0` success, `1` usage error, `2` invalid UUID.

## Example

```sh
$ uuidtoolkit generate -v 7
019b3e4a-1c20-7a1f-9c2d-4f6a8b0d2e5a

$ uuidtoolkit inspect 019b3e4a-1c20-7a1f-9c2d-4f6a8b0d2e5a
UUID:      019b3e4a-1c20-7a1f-9c2d-4f6a8b0d2e5a
Version:   7 (Unix time-ordered)
Variant:   RFC 9562 (10x)
Timestamp: 2026-12-06T06:00:00.123Z
Random A:  542
Nil:       false
Max:       false
```

## Running the tests

```sh
./build.sh test
```

45 JUnit 5 tests: parsing edge cases, all four variant families, v1/v7
timestamp round-trips, the RFC v5 test vector, unsigned sort order, and
CLI-level tests for every command and exit code.

## Tech stack

- Java 17, no runtime dependencies
- JUnit 5 (console-standalone jar, tests only)
