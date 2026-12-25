# Everything a value record (JDK 28 EA, JEP 401): does it help further?

> **TL;DR:** Not for validation speed. Making `Employee`, `Address` and `City` value records as well as
> `Optional` left allocation unchanged and gave no consistent speed-up; a few cases got slower. What it
> did change is memory layout: an employee with its address and city became **one 48-byte object
> instead of three totalling 64 bytes**. For reading existing objects, `--enable-preview` with
> ordinary records already gives the benefit.

Third step after [`optional-ea-jdk25`](../optional-ea-jdk25/README.md) (rules and data) and
[`optional-ea-jdk-28-valhalla`](../optional-ea-jdk-28-valhalla/README.md) (only `Optional` and other
JDK classes are value classes). The only source change is `record` → `value record` on the three
records. Lombok 1.18.48's `@Builder` works on them; the builders themselves are ordinary classes.

## Memory layout: the records are flattened

From `-XX:+PrintFieldLayout`
([full output](results/2026-12-25-jdk28-ea29-value-records-field-layout.txt)):

```
Address:  @8  FLAT 9/4   "city"     NULLABLE_NON_ATOMIC_FLAT    (instance size 32)
Employee: @8  FLAT 20/4  "address"  NULLABLE_NON_ATOMIC_FLAT    (instance size 48)
```

| | Ordinary records (calculated) | Value records (from the JVM) |
|---|---:|---:|
| `Employee` | 24 B | 48 B, with address and city inside |
| `Address` | 24 B | inside `Employee` |
| `City` | 16 B | inside `Address` |
| **Total per employee** | **64 B, 3 objects** | **48 B, 1 object** |

`builder-ea-jep-401` found that a 13-byte value isn't flattened into a field of an *ordinary* class,
because writes to it must be atomic. Here the containing classes are value classes themselves. Their
fields are final and set before anyone can see the object, which is probably why the JVM accepts the
non-atomic layout.

The list still holds references, one per employee.

## Results

Preview on in both columns; "ordinary" is the previous project. Bytes were identical in every row
below. The two columns come from separate runs.

| List | Version | Ordinary records (ns) | Value records (ns) |
|---|---|---:|---:|
| `COMBINATIONS` | `nullChecks` | 2.30 ± 0.02 | 2.33 ± 0.01 |
| | `optionalChain` | 2.50 ± 0.02 | 2.64 ± 0.04 |
| | `optionalPerField` | 2.61 ± 0.02 | **4.59 ± 0.01** |
| | `nullChecksAddressLast` | 9.94 ± 0.04 | 10.33 ± 0.07 |
| | `optionalFlatChain` | 10.36 ± 0.12 | 10.17 ± 0.53 |
| `EACH_CASE` | `nullChecks` | 44.4 ± 0.4 | 45.7 ± 2.2 |
| | `optionalChain` | 44.3 ± 0.2 | 44.0 ± 0.6 |
| | `optionalPerField` | 43.9 ± 0.2 | 45.7 ± 0.2 |
| | `nullChecksAddressLast` | 109.5 ± 1.0 | 108.0 ± 0.9 |
| | `optionalFlatChain` | 112.8 ± 2.0 | 108.3 ± 0.4 |
| `MOSTLY_VALID` | `nullChecks` | 126.9 ± 3.4 | 120.9 ± 0.8 |
| | `optionalChain` | 126.8 ± 3.5 | 129.6 ± 1.2 |
| | `optionalPerField` | 123.7 ± 2.3 | 124.2 ± 2.6 |
| | `nullChecksAddressLast` | 134.3 ± 5.0 | 134.6 ± 8.0 |
| | `optionalFlatChain` | 139.1 ± 1.0 | 134.2 ± 2.4 |
| `BAD_POSTAL` | `nullChecks` | 3.63 ± 0.14 | 4.18 ± 0.02 |
| | `optionalChain` | 3.68 ± 0.21 | 3.52 ± 0.83 |
| | `optionalPerField` | 3.24 ± 0.06 | 3.58 ± 0.02 |

`ALL_VALID` showed no measurable difference in any version, and `NULL_EMPLOYEE` stayed under 0.4 ns;
both are in the raw output.

### Escape analysis off

| List | Version | Ordinary records | Value records |
|---|---|---:|---:|
| `BAD_POSTAL` | `nullChecks` | 2.70 ns, 0 B | 3.30 ns, 0 B |
| | `optionalChain` | 2.87 ns, 0 B | **7.13 ns, 48 B** |
| | `optionalPerField` | 3.94 ns, 0 B | 4.52 ns, 0 B |
| `EACH_CASE` | `nullChecks` | 44.3 ns, 123 B | 44.0 ns, 123 B |
| | `optionalChain` | 44.5 ns, 123 B | **46.0 ns, 161 B** |
| | `optionalPerField` | 45.5 ns, 122 B | **61.1 ns, 192 B** |
| | `nullChecksAddressLast` | 109.3 ns, 335 B | 107.8 ns, 335 B |
| | `optionalFlatChain` | 111.7 ns, 335 B | 108.3 ns, 335 B |

## Reading the results

1. **There was nothing left to save on allocation.** The validators only read employees that already
   exist, and `Optional` already added 0 B with preview on. What remains is JMail's.
2. **Timings moved both ways, mostly by a few percent.** The email-heavy lists vary by that much
   between runs. The clear exception is `optionalPerField` on `COMBINATIONS`: 2.6 → 4.6 ns, the same
   in both forks. The cause wasn't investigated.
3. **Flattening can bring allocations back.** `Optional` stores its value as a plain reference. An
   address that lives inside its employee has no object of its own to point to, so one may have to be
   created. That would explain why the nested chain and the per-field chains allocate again with
   escape analysis off. With it on, no such allocation showed up. This wasn't checked in the compiler
   output.

## Where value records could pay off

Not tested here:

- **Creating** short-lived employees in hot code: map a request, validate it, discard it.
- **Lists far larger than the CPU cache**, where 48 B in one object should beat 64 B in three. The
  4,096 employees here take at most about 256 KB, so they fit in the L2 cache.

## Limits

Same machine, settings and early-access caveats as the
[previous project](../optional-ea-jdk-28-valhalla/README.md#limits). In `COMBINATIONS`, ordinary
employees share `Address` objects, while value records copy them into each employee.

## Raw JMH output and how to run it

[Main](results/2026-12-25-jdk28-ea29-value-records.json),
[escape analysis off](results/2026-12-25-jdk28-ea29-value-records-no-ea.json),
[address last](results/2026-12-25-jdk28-ea29-value-records-address-last.json),
[address last, escape analysis off](results/2026-12-25-jdk28-ea29-value-records-address-last-no-ea.json).

```bash
export JAVA_HOME=~/.jdks/openjdk-28-ea+29
mvn package
taskset -c 0-3 $JAVA_HOME/bin/java --enable-preview -jar target/benchmarks.jar -prof gc
```

A full run takes about 19 minutes. `--enable-preview` is required.
