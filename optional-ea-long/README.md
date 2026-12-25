# `Optional<Long>` vs. `OptionalLong` in a tight loop

> **TL;DR:** On JDK 25, `OptionalLong` is nearly free: 0 B, and 0.35 ns per number against 0.31 ns for a
> plain `long`. `Optional<Long>` takes 5.5 times as long as a plain `long`, but the `Optional` isn't the
> reason: escape analysis removes it, and what remains is the boxed `Long`. On JDK 28 the boxes go too,
> even without preview.

[A 2021 benchmark](https://pkolaczk.github.io/overhead-of-optional) summed a million numbers wrapped in
`Optional<Long>`, on JDK 8 to an early build of 17, and found that no JVM optimized the `Optional`s
away. It didn't include `OptionalLong`, which needs no boxed `Long`. This project repeats the loop with
it, on JDK 25 and on JDK 28 with value classes (JEP 401).

## What is measured

Each version sums a million numbers and skips one magic value. They differ in how a method says "skip
this one":

| Version | Returns | Objects per number, before optimization |
|---|---|---|
| `primitive` | `long`; the caller checks for the magic value | none |
| `nullableLong` | `Long` or `null` | `Long` |
| `optionalOfLong` | `Optional<Long>` | `Optional` and `Long` |
| `optionalLong` | `OptionalLong` | `OptionalLong` |

`offset` decides whether boxing can use the `Long` cache, which covers −128 to 127 by default:

- `0`: the numbers are 0 to 255, as in the original, so half of them are cached.
- `1000`: none are cached.

The three versions with objects also run with escape analysis off, to show what it removes.

## Results

Per number. Lower is better.

| Numbers | Version | JDK 25 | JDK 28, preview off | JDK 28, preview on |
|---|---|---:|---:|---:|
| 0 to 255 | `primitive` | 0.31 ns, 0 B | 0.38 ns, 0 B | 0.38 ns, 0 B |
| | `nullableLong` | 1.63 ± 0.14 ns, 12 B | 0.87 ns, 0 B | 0.38 ns, 0 B |
| | `optionalOfLong` | 1.69 ± 0.03 ns, 12 B | 0.87 ns, 0 B | 0.62 ns, 0 B |
| | `optionalLong` | **0.35 ns, 0 B** | **0.44 ns, 0 B** | **0.38 ns, 0 B** |
| 1000 to 1255 | `primitive` | 0.31 ns, 0 B | 0.38 ns, 0 B | 0.38 ns, 0 B |
| | `nullableLong` | 2.29 ns, 24 B | 0.79 ns, 0 B | 0.38 ns, 0 B |
| | `optionalOfLong` | 2.25 ± 0.03 ns, 24 B | 0.80 ns, 0 B | 0.47 ns, 0 B |
| | `optionalLong` | **0.35 ns, 0 B** | **0.45 ns, 0 B** | **0.38 ns, 0 B** |

With escape analysis off (`-XX:-DoEscapeAnalysis`):

| Numbers | Version | JDK 25 | JDK 28, preview off | JDK 28, preview on |
|---|---|---:|---:|---:|
| 0 to 255 | `nullableLong` | 1.48 ns, 12 B | 1.20 ± 0.06 ns, 8 B | 0.69 ns, 0 B |
| | `optionalOfLong` | 2.96 ± 0.12 ns, 28 B | 2.63 ± 0.10 ns, 24 B | 3.17 ± 0.07 ns, 24 B |
| | `optionalLong` | 2.14 ns, 24 B | 2.16 ± 0.14 ns, 24 B | 0.38 ns, 0 B |
| 1000 to 1255 | `nullableLong` | 2.40 ± 0.28 ns, 24 B | 1.59 ns, 16 B | 0.57 ns, 0 B |
| | `optionalOfLong` | 3.81 ± 0.16 ns, 40 B | 2.90 ± 0.03 ns, 32 B | 3.08 ns, 32 B |
| | `optionalLong` | 2.11 ± 0.06 ns, 24 B | 2.06 ± 0.03 ns, 24 B | 0.38 ns, 0 B |

Compact object headers, off by default in JDK 25 and on in this JDK 28 build, explain why a boxed `Long`
shrinks from 24 to 16 B even with escape analysis off. The header goes from 12 to 8 bytes, so header and
value fit in exactly 16. `Optional` (16 B) and `OptionalLong` (24 B) stay the same size because of padding.
These sizes are calculated, and they match the measured allocations. See
[the other project](../optional-ea-jdk-28-valhalla/README.md#comparing-with-jdk-25-compact-object-headers)
for a test with the feature off.

Errors up to 0.02 ns are left out. Raw JMH output: [JDK 25](results/2026-12-25-jdk25.json), JDK 28 with
[preview off](results/2026-12-25-jdk28-ea29-no-preview.json) and
[on](results/2026-12-25-jdk28-ea29-preview.json).

## Reading the results

1. **`OptionalLong` is nearly free on JDK 25.** Escape analysis removes all of it: 24 B per number without,
   0 B with. About 0.05 ns remains.
2. **What `Optional<Long>` still costs on JDK 25 is boxing.** It allocates exactly as much as
   `nullableLong`, which has no `Optional` at all: 24 B for each number outside the `Long` cache. So this
   JDK does remove the `Optional`, unlike those in the 2021 benchmark.
3. **JDK 28 removes the boxes even without preview.** `Optional<Long>` drops to 0 B, but still takes twice
   as long as `OptionalLong`. Which change in the JDK did this wasn't investigated.
4. **With value classes, `OptionalLong` costs the same as a plain `long`,** and that doesn't depend on
   escape analysis. `Optional<Long>` is still slower, at 0.47–0.62 ns.
5. **`Optional<Long>` does still depend on escape analysis, even with preview on.** With it off, it
   allocates as much as with preview off. That differs from the `Optional`s in
   [`../optional-ea-jdk-28-valhalla`](../optional-ea-jdk-28-valhalla/README.md), which allocated nothing
   either way. The cause wasn't investigated.

## Limits

- One laptop (Core 5 120U), pinned to CPUs 0–3, with some background services running. JDK 28 is an
  early-access build. Differences between JDKs under about 0.1 ns, such as `primitive` itself, may not
  mean anything.
- 2 forks × 5 one-second iterations; errors are 99.9% confidence intervals.
- This is a best case for the JIT: one tiny loop, always the same pattern, and everything inlined. It shows
  what the compiler can remove, not what it will remove in larger code.
- The 2021 benchmark ran on other hardware and other JDKs, so its times can't be compared with these.

## Run it

```bash
mvn package
JAVA_28=~/.jdks/openjdk-28-ea+29/bin/java ./run.sh
```

That takes about 16 minutes. Without `JAVA_28`, only JDK 25 runs, in about 5. The raw JMH output goes to
`target/results/`. `CPUS` sets the CPUs to pin to: the default, 0–3, are the performance cores of a
Core 5 120U.
