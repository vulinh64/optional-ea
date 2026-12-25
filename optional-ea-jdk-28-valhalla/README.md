# `Optional` as a value class (JDK 28 EA, JEP 401): is it free?

> **TL;DR:** In these tests, yes for memory and close to it for time. With `--enable-preview`,
> `Optional` is a value class, and the `Optional` versions allocated nothing beyond what plain null
> checks did, even with escape analysis off. Extra time was at most 0.3 ns per object on the lists
> run with escape analysis on, down from as much as 8 ns without preview. Even starting a new chain
> for every field stopped being expensive.
>
> Preview mode isn't free everywhere: on one list it made all three versions, null checks included,
> 0.4–1.0 ns slower.

Follow-up to [`../optional-ea-jdk25`](../optional-ea-jdk25/README.md), with the same Java source,
rules and data; see that README for them. `Employee`, `Address` and `City` are still ordinary
records: only the JDK's own classes change.

## How the effect was isolated

In JDK 28 EA build 29, `Optional` is a value class only with `--enable-preview`
(`Optional.class.isValue()` returns `true` with the flag and `false` without). So the jar is compiled
**without** preview features and run both ways. Same JDK, same bytecode: only the flag differs.

`Integer` becomes a value class too, which matters to `optionalPerField` because it boxes the age.

## Results

Per employee. "Extra" is the difference from `nullChecks` in the same mode.

### Extra memory

| List | Version | Preview off | Preview on |
|---|---|---:|---:|
| `COMBINATIONS` | `optionalChain` | +19.1 B | **0 B** |
| | `optionalPerField` | +21.7 B | **0 B** |
| `EACH_CASE` | `optionalChain` | +38.7 B | **0 B** |
| | `optionalPerField` | +118.9 B | **−1.0 B** |
| `MOSTLY_VALID` | `optionalChain` | +46.7 B | **0 B** |
| | `optionalPerField` | +168.3 B | **−0.1 B** |
| `ALL_VALID`, `BAD_POSTAL`, `NULL_EMPLOYEE` | both | 0 B | 0 B |

### Time (ns)

| List | Preview | `nullChecks` | `optionalChain` | `optionalPerField` |
|---|---|---:|---:|---:|
| `COMBINATIONS` | off | 2.31 ± 0.02 | 4.31 ± 0.06 | 10.66 ± 0.20 |
| | **on** | 2.30 ± 0.02 | **2.50 ± 0.02** | **2.61 ± 0.02** |
| `EACH_CASE` | off | 45.4 ± 0.6 | 51.2 ± 0.4 | 52.9 ± 1.0 |
| | **on** | 44.4 ± 0.4 | **44.3 ± 0.2** | **43.9 ± 0.2** |
| `MOSTLY_VALID` * | off | 122.6 ± 5.2 | 126.5 ± 0.8 | 130.7 ± 3.0 |
| | **on** | 126.9 ± 3.4 | **126.8 ± 3.5** | **123.7 ± 2.3** |
| `ALL_VALID` | off | 134.3 ± 0.9 | 131.8 ± 1.9 | 131.0 ± 0.7 |
| | **on** | 138.7 ± 8.8 | 133.3 ± 0.9 | 131.7 ± 0.7 |
| `BAD_POSTAL` * | off | 2.65 ± 0.04 | 2.68 ± 0.01 | 2.86 ± 0.01 |
| | **on** | 3.63 ± 0.14 | 3.68 ± 0.21 | 3.24 ± 0.06 |
| `NULL_EMPLOYEE` | off | 0.36 | 0.36 | 0.36 |
| | **on** | 0.29 ± 0.13 | 0.37 | 0.37 |

\* From a rerun with 5 forks, because the first run's timings were inconsistent. The memory results
were the same in both runs.

### Escape analysis off (`-XX:-DoEscapeAnalysis`)

| List | Preview | `nullChecks` | `optionalChain` | `optionalPerField` |
|---|---|---:|---:|---:|
| `BAD_POSTAL` | off | 2.66 ns, 0 B | 5.47 ns, 48 B | 23.35 ns, 240 B |
| | **on** | 2.70 ns, 0 B | **2.87 ns, 0 B** | **3.94 ns, 0 B** |
| `EACH_CASE` | off | 44.4 ns, 127 B | 51.4 ns, 165 B | 57.4 ns, 315 B |
| | **on** | 44.3 ns, 123 B | **44.5 ns, 123 B** | **45.5 ns, 122 B** |

## Reading the results

1. **The memory cost is gone.** Without preview, escape analysis has to prove that each `Optional`
   can be removed, and on mixed data it often can't. A value object has no identity, so C2 can handle
   it as its field alone.
2. **Here, it doesn't depend on escape analysis.** With it off, a chain per field goes from 15 `Optional`s
   (240 B) to none, and from 23.4 ns to 3.9 ns. That isn't always so: `Optional<Long>` in
   [`../optional-ea-long`](../optional-ea-long/README.md) still allocates with escape analysis off.
3. **The style matters much less.** On `COMBINATIONS`, a chain per field took 4.6× as long as null
   checks without preview and 1.1× with it.
4. **Preview made `BAD_POSTAL` slower for every version.** Null checks went from 2.65 to 3.63 ns in
   the 5-fork rerun, although they use no `Optional`. So it isn't a cost of `Optional`. With escape
   analysis off, the slowdown disappears for null checks (2.70 ns). The cause wasn't investigated.
5. **Where the email parser dominates, timing can't separate the versions.** On `ALL_VALID` and, with
   preview, `MOSTLY_VALID`, the differences are within a few percent and don't favour null checks.

## Address last: one flat chain

Name, age and email are checked first, then the chain maps to the address and city, with no nesting.

| List | Preview | `nullChecksAddressLast` | `optionalFlatChain` |
|---|---|---:|---:|
| `COMBINATIONS` | off | 9.93 ± 0.06 ns, 23 B | 12.59 ± 0.57 ns, 39 B |
| | **on** | 9.94 ± 0.04 ns, 23 B | **10.36 ± 0.12 ns, 23 B** |
| `EACH_CASE` | off | 110.6 ± 6.1 ns, 317 B | 118.9 ± 2.8 ns, 352 B |
| | **on** | 109.5 ± 1.0 ns, 317 B | **112.8 ± 2.0 ns, 317 B** |
| `MOSTLY_VALID` | off | 130.5 ± 2.7 ns, 424 B | 135.3 ± 3.4 ns, 470 B |
| | **on** | 134.3 ± 5.0 ns, 424 B | **139.1 ± 1.0 ns, 424 B** |
| `ALL_VALID` | off | 136.6 ± 8.3 ns, 440 B | 132.0 ± 1.2 ns, 440 B |
| | **on** | 134.5 ± 0.9 ns, 440 B | 131.5 ± 3.0 ns, 440 B |
| `EACH_CASE`, escape analysis off | off | 113.0 ± 6.9 ns, 346 B | 117.4 ± 1.1 ns, 381 B |
| | **on** | 109.3 ± 0.7 ns, 335 B | **111.7 ± 0.8 ns, 335 B** |

The extra memory is gone here too. A small time cost remains with preview on: about 3% on `EACH_CASE`.

Raw JMH output: preview on ([EA on](results/2026-12-25-jdk28-ea29-preview-address-last.json),
[off](results/2026-12-25-jdk28-ea29-preview-address-last-no-ea.json)), preview off
([EA on](results/2026-12-25-jdk28-ea29-no-preview-address-last.json),
[off](results/2026-12-25-jdk28-ea29-no-preview-address-last-no-ea.json)).

## Comparing with JDK 25: compact object headers

JDK 27 and later use 8-byte object headers by default; JDK 25 uses 12. Objects are then padded to a
multiple of 8 bytes, so only some of them shrink:

| Object | JDK 25 | JDK 28 |
|---|---:|---:|
| `Optional` | 16 B | 12 B, padded to 16 B |
| `Integer` | 16 B | 12 B, padded to 16 B |
| `Employee` | 28 B, padded to 32 B | 24 B |

These sizes are calculated, not measured. The effect on the totals was measured with
`-XX:-UseCompactObjectHeaders` on JDK 28, preview off:

| `nullChecks` | JDK 25 | JDK 28, compact headers off | JDK 28 default |
|---|---:|---:|---:|
| `ALL_VALID` | 488 B | 488 B | 440 B |
| `EACH_CASE` | 127.6 B | 127.6 B | 115.5 B |

So the smaller JDK 28 baseline comes from the headers (in JMail's objects), not from value classes.
Compare each `Optional` version with `nullChecks` on the same JDK, not totals across JDKs.

## Limits

- Early-access build with a preview feature: behaviour may change before release.
- One laptop (Core 5 120U), pinned to CPUs 0–3, with some background services running. Differences
  under about 1 ns can come from how the JIT happened to compile a loop, as `BAD_POSTAL` shows.
- Here the `Optional`s are created and used within one validator. An `Optional` stored in a field or
  collection, or passed through interfaces or generic code, may still be allocated. Not tested.
- Errors are 99.9% confidence intervals: 2 forks × 5 iterations, or 5 × 3 for the rerun.

## Raw JMH output

In [`results/`](results), all prefixed `2026-12-25-jdk28-ea29-`:

| Preview on | Preview off |
|---|---|
| [`preview`](results/2026-12-25-jdk28-ea29-preview.json) | [`no-preview`](results/2026-12-25-jdk28-ea29-no-preview.json) |
| [`preview-no-ea`](results/2026-12-25-jdk28-ea29-preview-no-ea.json) | [`no-preview-no-ea`](results/2026-12-25-jdk28-ea29-no-preview-no-ea.json) |
| [`preview-rerun-5-forks`](results/2026-12-25-jdk28-ea29-preview-rerun-5-forks.json) | [`no-preview-rerun-5-forks`](results/2026-12-25-jdk28-ea29-no-preview-rerun-5-forks.json) |
| | [`no-preview-no-compact-headers`](results/2026-12-25-jdk28-ea29-no-preview-no-compact-headers.json) |

## Run it

Needs a JDK 28 early-access build from <https://jdk.java.net/28/>. Maven must run on it too. The tests
run in both modes.

```bash
export JAVA_HOME=~/.jdks/openjdk-28-ea+29
mvn package
taskset -c 0-3 $JAVA_HOME/bin/java --enable-preview -jar target/benchmarks.jar -prof gc  # value class
taskset -c 0-3 $JAVA_HOME/bin/java -jar target/benchmarks.jar -prof gc                   # ordinary class
```

Each full run takes about 19 minutes. `taskset` picks this CPU's performance cores; adjust or drop it
elsewhere.
