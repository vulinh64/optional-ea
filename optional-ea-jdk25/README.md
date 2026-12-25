# What does `Optional` cost compared with null checks on a nested object?

> **TL;DR:** On a nested object, a single `Optional` chain adds a small overhead over null checks: a
> few nanoseconds and at most about 50 bytes per object in our tests. That is negligible next to real
> work such as validating an email, but it isn't zero, and it can matter in very hot loops. Avoid
> starting a new chain for every field.
>
> Unlike the builder in `builder-ea`, HotSpot's escape analysis does **not** always remove the
> `Optional`s.

Follow-up with `Optional` as a value class (JEP 401):
[`../optional-ea-jdk-28-valhalla`](../optional-ea-jdk-28-valhalla/README.md).

## What was measured

`Employee` → `Address` → `City`, all records. The rules, in the order they are checked:

| Field | Rule |
|---|---|
| employee | not null |
| name | not empty (`StringUtils`, commons-lang3) |
| age | at least 18 |
| address | not null |
| line 1 | not empty (line 2 has no rule) |
| city | not null |
| city name | not null (empty is allowed) |
| postal code | six digits, 100000–999999 |
| email | valid according to `JMail.isValid` |

The original request said "5 characters, 100000 to 999999". No value satisfies both, so the range
was kept and the length is 6.

[`EmployeeValidators`](src/main/java/lab/ea/EmployeeValidators.java) has three versions, with the
same rules, order and early exit:

- `nullChecks`: plain `if` statements.
- `optionalChain`: one chain on the employee, with one nested chain for address and city.
- `optionalPerField`: a new `Optional.ofNullable(employee).map(…)…` chain for every field.

So `optionalPerField` differs from `optionalChain` in two ways: it creates more `Optional`s, and it walks
from the employee to the address and city again for each field. It doesn't stand for all code with several
`Optional`s: keeping the address in a variable, for example, would avoid some of the repeated walking.

The tests check all three against 24 named cases, and against each other on all 3,625 combinations
of null, empty, invalid and valid values.

## Results

Per employee, over a list of 4,096. Lower is better.

| List | `nullChecks` | `optionalChain` | `optionalPerField` |
|---|---:|---:|---:|
| `NULL_EMPLOYEE` (stops at the first rule) | 0.36 ± <0.01 ns, 0 B | 0.39 ± <0.01 ns, 0 B | 0.39 ± <0.01 ns, 0 B |
| `BAD_POSTAL` (whole walk, no email) | 3.83 ± 0.14 ns, 0 B | 4.77 ± 0.04 ns, 16 B | 5.63 ± 0.40 ns, 0 B |
| `COMBINATIONS` (all 3,625, mostly early failures) | 2.19 ± 0.05 ns, 1 B | 4.17 ± 0.08 ns, 20 B | 10.29 ± 0.28 ns, 18 B |
| `EACH_CASE` (24 cases, equal shares) | 42.7 ± 0.5 ns, 128 B | 48.5 ± 2.2 ns, 166 B | 52.7 ± 0.5 ns, 232 B |
| `MOSTLY_VALID` (90% valid) | 118.2 ± 0.6 ns, 440 B | 123.9 ± 1.9 ns, 487 B | 134.2 ± 1.0 ns, 592 B |
| `ALL_VALID` | 131.6 ± 2.6 ns, 488 B | 127.9 ± 2.0 ns, 488 B | 125.3 ± 1.6 ns, 488 B |

With escape analysis off (`-XX:-DoEscapeAnalysis`):

| List | `nullChecks` | `optionalChain` | `optionalPerField` |
|---|---:|---:|---:|
| `BAD_POSTAL` | 3.66 ± 0.49 ns, 0 B | 6.63 ± 0.32 ns, 48 B | 23.90 ± 0.11 ns, 240 B |
| `EACH_CASE` | 45.0 ± 1.6 ns, 139 B | 52.2 ± 2.4 ns, 177 B | 62.6 ± 0.4 ns, 327 B |

Raw JMH output: [escape analysis on](results/2026-12-25-jdk25.json),
[off](results/2026-12-25-jdk25-no-ea.json).

## Reading the results

1. **The email parser dominates.** A valid employee takes about 130 ns and 488 B in every version;
   without the email step, the whole walk takes 4–6 ns. The 488 B are JMail's, since `nullChecks`
   allocates nothing itself.
2. **`BAD_POSTAL` isolates the `Optional` cost.** With escape analysis off, the bytes match the
   source: 3 `Optional`s × 16 B = 48 B for the chain, and 15 × 16 B = 240 B per field.
3. **Escape analysis removes many `Optional`s, not all.** On `BAD_POSTAL` it removes all 15 of the
   per-field ones, but one of the chain's three survives (16 B). The main reason is that `filter`
   returns either the same `Optional` or the shared empty one, and C2 can't always remove an object
   where such paths merge; see [below](#why-some-optionals-survive-patching-filter).
   This describes C2 in this JDK, not escape analysis in general.
4. **Mixed data is the harder case.** On uniform lists every branch goes the same way. On mixed lists
   more `Optional`s survive, and `optionalPerField` is up to 4.7× slower than null checks
   (`COMBINATIONS`), although that is still only 8 ns.
5. **`ALL_VALID` doesn't show that `Optional` is faster.** The 3–5% differences run the "wrong" way.
   That is more likely down to how the JIT compiled each version around the parser; the cause wasn't
   investigated.

## Why some `Optional`s survive: patching `filter`

To test the explanation above, the same benchmark ran against patched versions of the JDK's own
`java.util.Optional` (`--patch-module`). In one, `filter` always returns a new `Optional`; in the
other, `ofNullable` does. Either way, that method no longer chooses between two objects. The control
is the unchanged source, recompiled and patched in the same way.

Extra memory of `optionalChain` over `nullChecks`, escape analysis on:

| List | JDK's own | Control | `filter` patched | `ofNullable` patched |
|---|---:|---:|---:|---:|
| `BAD_POSTAL` | 16.0 B | 16.0 B | **0 B** | 16.0 B |
| `COMBINATIONS` | 19.1 B | 19.1 B | **0.8 B** | 19.1 B |
| `EACH_CASE` | 38.6 B | 38.6 B | **10.7 B** | 44.2 B |
| `MOSTLY_VALID` | 46.7 B | 46.7 B | **15.3 B** | 47.0 B |

- **`filter` is the main cause.** Without its merge, 67–100% of the extra memory goes away, even
  though the source now creates more objects. Patching `ofNullable` doesn't help.
- **It isn't the only cause.** What keeps the last 11–15 B on `EACH_CASE` and `MOSTLY_VALID` wasn't
  investigated.
- **`BAD_POSTAL` is the least stable list.** In shorter trial runs, not published here, the control
  gave 32 B and the `ofNullable` patch 0 B. The mixed lists gave the same picture every time.
- **Only the memory is reported.** The times were too noisy in this run to compare the versions.
  They are in the raw output.

`nullChecks` allocated the same in all four, so patching doesn't affect the baseline.

Raw JMH output: [JDK's own](results/2026-12-25-jdk25-patched-optional-stock.json),
[control](results/2026-12-25-jdk25-patched-optional-control.json),
[`filter`](results/2026-12-25-jdk25-patched-optional-filter.json),
[`ofNullable`](results/2026-12-25-jdk25-patched-optional-of-nullable.json).

## Do the lambdas cost anything?

None of the lambdas in the validators captures a variable, so the JVM can reuse one object for each. The
numbers with escape analysis off agree: 48 B and 240 B are exactly the `Optional`s.

`CapturingLambdaBenchmark` tests the other case. It runs a short chain (name, then age) with the minimum
age either as a constant, `e -> e.age() >= MIN_AGE`, or as a captured `int` parameter,
`e -> e.age() >= minAge`:

| Mode | List | Constant | Captured |
|---|---|---:|---:|
| Default | `ALL_VALID` | 1.35 ± 0.02 ns, 0 B | 1.45 ± 0.08 ns, 0 B |
| | `COMBINATIONS` | 2.66 ± 0.02 ns, 16 B | 2.98 ± 0.05 ns, 16 B |
| Escape analysis off | `ALL_VALID` | 2.80 ± 0.03 ns, 16 B | 4.29 ± 0.10 ns, **32 B** |
| | `COMBINATIONS` | 2.86 ± 0.03 ns, 16 B | 4.06 ± 0.05 ns, **32 B** |
| `filter` not inlined | `ALL_VALID` | 5.51 ± 0.11 ns, 16 B | 6.43 ± 0.11 ns, **32 B** |
| | `COMBINATIONS` | 11.2 ± 2.0 ns, 16 B | 12.1 ± 2.5 ns, **32 B** |

- **A capturing lambda is a new 16 B object each time,** and escape analysis removes it when `filter` is
  inlined. It then adds no memory and 0.1–0.3 ns.
- **It comes back when `filter` isn't inlined,** because the lambda is then passed to a real call and
  escapes. Inlining was turned off by hand here (`-XX:CompileCommand=dontinline`), to imitate code where
  C2 gives up on it.
- The constant version never allocates for its lambda: its 16 B are the `Optional`.

2 forks × 5 one-second iterations, after 3 for warm-up. Raw JMH output:
[results](results/2026-12-25-jdk25-capturing-lambda.json).

## Address last: one flat chain

`optionalFlatChain` checks name, age and email first, then maps to the address and city, so nothing is
nested. `nullChecksAddressLast` applies the same order.

| List | `nullChecksAddressLast` | `optionalFlatChain` |
|---|---:|---:|
| `COMBINATIONS` | 9.26 ± 0.06 ns, 24 B | 13.05 ± 0.46 ns, 41 B |
| `EACH_CASE` | 104.7 ± 0.5 ns, 351 B | 111.0 ± 2.2 ns, 386 B |
| `MOSTLY_VALID` | 124.8 ± 0.5 ns, 470 B | 128.0 ± 0.5 ns, 516 B |
| `ALL_VALID` | 126.7 ± 1.6 ns, 488 B | 127.3 ± 2.3 ns, 488 B |
| `EACH_CASE`, escape analysis off | 107.9 ± 0.9 ns, 380 B | 115.6 ± 0.7 ns, 415 B |

`Optional` adds 1–6 ns, much as before. Moving the email check forward costs far more: null checks on
`EACH_CASE` went from 43 to 105 ns, because employees with an invalid address now have their email
parsed first.

Raw JMH output: [escape analysis on](results/2026-12-25-jdk25-address-last.json),
[off](results/2026-12-25-jdk25-address-last-no-ea.json).

## Limits

- One machine: Core 5 120U laptop, Temurin 25.0.5.1, `powersave` governor, pinned to CPUs 0–3 (the
  performance cores). Some background services were running. Compare the versions with each other
  rather than relying on the absolute times.
- 2 forks × 5 one-second iterations; errors are 99.9% confidence intervals.
- The lists are shuffled with a fixed seed, but every pass repeats the same 4,096 employees in the same
  order, and they share string values. Branch prediction and caching may therefore do better than on
  production data. Another seed wouldn't change that; a much longer list might.
- No list isolates mixed data without the email parser. `BAD_POSTAL` never reaches it, but is uniform.
  `COMBINATIONS` is mixed and reaches it for only 32 of its 4,096 employees, but nearly all of them fail
  early.
- Only code fully compiled by C2 was measured, not startup or the interpreter.

## Run it

```bash
mvn package
taskset -c 0-3 java -jar target/benchmarks.jar -prof gc
```

That runs everything, about 23 minutes. The published run of the original benchmark left out four lists with escape analysis
off, and took about 9:

```bash
taskset -c 0-3 java -jar target/benchmarks.jar 'Benchmark\.(nullChecks|optionalChain|optionalPerField)$' -prof gc
taskset -c 0-3 java -jar target/benchmarks.jar 'OptionalVsNullCheckBenchmark\..*WithNoEA$' -p scenario=EACH_CASE,BAD_POSTAL -prof gc
```

The capturing lambda benchmark alone takes about 4:

```bash
taskset -c 0-3 java -jar target/benchmarks.jar CapturingLambda -prof gc
```

`taskset` picks the performance cores of this CPU; adjust or drop it elsewhere.

The patched `Optional` experiment has its own [script](experiments/run-patched-optional.sh), about 13
minutes. It needs a JDK 25 that includes `lib/src.zip`:

```bash
experiments/run-patched-optional.sh
```
