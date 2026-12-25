package lab.ea;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Sums a million numbers and skips one magic value, with four ways to say "skip this one". Based on
 * <a href="https://pkolaczk.github.io/overhead-of-optional">a 2021 benchmark</a> that had the first
 * three; {@link #optionalLong} is the addition. Scores are per number.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class OptionalLongBenchmark {

  static final int COUNT = 1_000_000;

  private static final int MASK = 0xFF;
  private static final long MAGIC = 7;
  private static final String NO_EA = "-XX:-DoEscapeAnalysis";

  /**
   * Added to every number. With 0 they are 0 to 255, as in the original, so {@code Long.valueOf}
   * takes half of them from its cache (up to 127). With 1000 none are cached.
   */
  @Param({"0", "1000"})
  public long offset;

  /** The baseline: no objects, the caller checks for the magic value. */
  @Benchmark
  @OperationsPerInvocation(COUNT)
  public long primitive() {
    return sumPrimitive();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  public long nullableLong() {
    return sumNullableLong();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  public long optionalOfLong() {
    return sumOptionalOfLong();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  public long optionalLong() {
    return sumOptionalLong();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public long nullableLongWithNoEA() {
    return sumNullableLong();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public long optionalOfLongWithNoEA() {
    return sumOptionalOfLong();
  }

  @Benchmark
  @OperationsPerInvocation(COUNT)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public long optionalLongWithNoEA() {
    return sumOptionalLong();
  }

  private long sumPrimitive() {
    long sum = 0;
    for (long i = 0; i < COUNT; i++) {
      long number = numberAt(i, offset);
      if (number != MAGIC + offset) {
        sum += number;
      }
    }
    return sum;
  }

  private long sumNullableLong() {
    long sum = 0;
    for (long i = 0; i < COUNT; i++) {
      Long number = nullableLongAt(i, offset);
      if (number != null) {
        sum += number;
      }
    }
    return sum;
  }

  private long sumOptionalOfLong() {
    long sum = 0;
    for (long i = 0; i < COUNT; i++) {
      Optional<Long> number = optionalOfLongAt(i, offset);
      if (number.isPresent()) {
        sum += number.get();
      }
    }
    return sum;
  }

  private long sumOptionalLong() {
    long sum = 0;
    for (long i = 0; i < COUNT; i++) {
      OptionalLong number = optionalLongAt(i, offset);
      if (number.isPresent()) {
        sum += number.getAsLong();
      }
    }
    return sum;
  }

  private static long numberAt(long i, long offset) {
    return (i & MASK) + offset;
  }

  private static Long nullableLongAt(long i, long offset) {
    long number = numberAt(i, offset);
    return number == MAGIC + offset ? null : Long.valueOf(number);
  }

  private static Optional<Long> optionalOfLongAt(long i, long offset) {
    long number = numberAt(i, offset);
    return number == MAGIC + offset ? Optional.empty() : Optional.of(number);
  }

  private static OptionalLong optionalLongAt(long i, long offset) {
    long number = numberAt(i, offset);
    return number == MAGIC + offset ? OptionalLong.empty() : OptionalLong.of(number);
  }
}
