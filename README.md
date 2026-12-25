# `Optional` vs. traditional null checks on a nested object

> **TL;DR:** extra cost per object of `Optional` over plain null checks:
>
> | Setup | One `Optional` chain | A new chain for every field |
> |---|---|---|
> | **JDK 25** | small: 2–6 ns, 19–47 B | 8–16 ns, 17–153 B |
> | **JDK 28, preview off** | about the same: 2–6 ns, 19–47 B | about the same: 7–8 ns, 22–168 B |
> | **JDK 28, preview on** (`Optional` is a value class, JEP 401) | **almost none: at most 0.2 ns, 0 B** | **almost none: at most 0.3 ns, 0 B** |
>
> **Today:** a single `Optional` chain adds very little over null checks: a few nanoseconds and at most
> about 50 bytes per object in our tests. In most business validation that doesn't matter, because the
> real work, such as validating an email (about 130 ns here) or calling a database, costs far more.
> Choose whichever is easier to read. The exception is a very hot loop that does little else, where
> null checks are still the better choice.
>
> **With JEP 401 (JDK 28, preview on):** `Optional` becomes a value class, and that small overhead
> nearly disappears. In our tests it allocated no extra memory, and the extra time was close to zero
> in most cases. Upgrading to JDK 28 isn't enough: it takes `--enable-preview`.
>
> **Check order can matter more than either.** Running the slow email check before the address checks
> took plain null checks from 43 to 105 ns on a list with many invalid addresses, but only from 118 to
> 125 ns on one where 90% of employees are valid (JDK 25).

The ranges cover the three mixed lists of employees (`COMBINATIONS`, `EACH_CASE`, `MOSTLY_VALID`),
with escape analysis on. They are for a chain with the address check nested in it; for a flat chain,
see [below](#flat-chain-checking-the-address-last). Each difference is against null checks in the same setup, because compact
object headers (`-XX:+UseCompactObjectHeaders`) are on by default from JDK 27, which lowers the totals for every version; see
[the comparison with JDK 25](optional-ea-jdk-28-valhalla/README.md#comparing-with-jdk-25-compact-object-headers).

On one uniform list (`BAD_POSTAL`), preview mode made all three versions 0.4–1.0 ns slower, null
checks included. The cause wasn't investigated.

## What these results do and don't show

- **Measured:** the time and allocation of these validators, on one laptop, with two builds of HotSpot
  (Temurin 25.0.5.1 and JDK 28 EA build 29), in code fully compiled by C2.
- **About HotSpot, not Java in general:** which `Optional`s go away is decided by C2's escape analysis
  and scalar replacement. The Java specifications don't promise either, and the outcome depends on
  inlining, control flow and the JDK version. Other JVMs may behave differently.
- **The cost is absolute, its weight is relative:** a few nanoseconds are about 5% of a validation that
  parses an email (`MOSTLY_VALID`), but nearly double the time of one that rarely gets that far
  (`COMBINATIONS`: 2.2 to 4.2 ns). Both are for one chain on JDK 25.
- **Value classes don't make every `Optional` free:** every `Optional` here is created and used within
  one validator. Not tested: an `Optional` stored in a field or collection, returned from a method that
  isn't inlined, or passed through an interface or generic code. There is already one counterexample: with
  escape analysis off, `Optional<Long>` in [`optional-ea-long`](optional-ea-long/README.md) allocated
  24–32 B per number even with preview on.
- **Preview means preview:** JEP 401 is off by default in this build and may still change.

## Going further: value records everywhere

Making `Employee`, `Address` and `City` value records too brought no consistent speed-up and no change
in allocation, since the validators only read objects that already exist. A few cases got slower: a
chain per field on `COMBINATIONS` went from 2.6 to 4.6 ns. The gain is in layout: each employee becomes
one 48-byte object instead of three totalling 64 bytes.

## Flat chain: checking the address last

Checking name, age and **email** before `map` moves on to the address lets one flat `Optional` chain
cover the whole employee, with no nested chain. Null checks in the same order are the baseline.
Extra cost of the flat chain:

| List | JDK 25 | JDK 28, preview off | JDK 28, preview on |
|---|---:|---:|---:|
| `COMBINATIONS` | +3.8 ns, +17 B | +2.7 ns, +17 B | **+0.4 ns, 0 B** |
| `EACH_CASE` | +6.2 ns, +35 B | +8.4 ns, +35 B | **+3.3 ns, 0 B** |
| `MOSTLY_VALID` | +3.2 ns, +46 B | +4.8 ns *, +46 B | +4.8 ns *, **0 B** |
| `ALL_VALID` | +0.6 ns *, 0 B | −4.6 ns *, 0 B | −3.0 ns *, 0 B |

\* Within the error bars.

- **`Optional` costs about the same as in the nested chain,** and value classes again remove all of
  the extra memory. On `EACH_CASE`, about 3% extra time remains with preview on.
- **The order of the checks matters far more than `Optional`.** The email check is the slowest, and it
  now also runs for employees whose address is invalid. Plain null checks on `EACH_CASE` went from 43
  to 105 ns on JDK 25. The flat chain is easier to read, but where many addresses are invalid, the
  nested chain with the email last is much cheaper.

## Details

| Project | Covers |
|---|---|
| [`optional-ea-jdk25`](optional-ea-jdk25/README.md) | the validation rules, the test data and the JDK 25 results |
| [`optional-ea-jdk-28-valhalla`](optional-ea-jdk-28-valhalla/README.md) | JDK 28 EA build 29, preview off and on, and the effect of compact object headers |
| [`optional-ea-jdk-28-valhalla-value-records`](optional-ea-jdk-28-valhalla-value-records/README.md) | the same with `Employee`, `Address` and `City` as value records, preview on |
| [`optional-ea-long`](optional-ea-long/README.md) | a separate, smaller test: `Optional<Long>` against `OptionalLong` in a tight loop |

The first three use the same Java source, apart from `record` becoming `value record` in the third. Measured with JMH on one laptop, and JDK 28 is an early-access build,
so rely on the comparisons more than on the exact numbers.
