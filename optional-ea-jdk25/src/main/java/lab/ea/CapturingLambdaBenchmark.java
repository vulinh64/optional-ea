package lab.ea;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.apache.commons.lang3.StringUtils;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Does a lambda that captures a variable cost more than one that doesn't? The same short chain, with
 * the minimum age as a constant or as a captured parameter. Scores are per employee.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class CapturingLambdaBenchmark {

  /** What the list holds. */
  public enum Scenario {
    COMBINATIONS,
    ALL_VALID
  }

  private static final int SIZE = 4096;
  private static final int MIN_AGE = 18;
  private static final String NO_EA = "-XX:-DoEscapeAnalysis";

  /** The lambda is passed to a real call, so it escapes. */
  private static final String NO_INLINE =
      "-XX:CompileCommand=dontinline,java.util.Optional::filter";

  @Param public Scenario scenario;

  /** The same value as the constant, but the compiler can't know that. */
  @Param("18")
  public int minAge;

  private List<Employee> employees;

  @Setup
  public void setup() {
    employees =
        switch (scenario) {
          case COMBINATIONS -> Employees.combinations(SIZE);
          case ALL_VALID -> Employees.only(EmployeeCase.VALID, SIZE);
        };
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int constant() {
    return countWithConstant();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int captured() {
    return countWithCaptured();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int constantWithNoEA() {
    return countWithConstant();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int capturedWithNoEA() {
    return countWithCaptured();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_INLINE)
  public int constantWithNoInline() {
    return countWithConstant();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_INLINE)
  public int capturedWithNoInline() {
    return countWithCaptured();
  }

  private int countWithConstant() {
    int adults = 0;
    for (Employee employee : employees) {
      if (isNamedAdult(employee)) {
        adults++;
      }
    }
    return adults;
  }

  private int countWithCaptured() {
    int adults = 0;
    for (Employee employee : employees) {
      if (isNamedAdult(employee, minAge)) {
        adults++;
      }
    }
    return adults;
  }

  static boolean isNamedAdult(Employee employee) {
    return Optional.ofNullable(employee)
        .filter(e -> StringUtils.isNotEmpty(e.name()))
        .filter(e -> e.age() >= MIN_AGE)
        .isPresent();
  }

  static boolean isNamedAdult(Employee employee, int minAge) {
    return Optional.ofNullable(employee)
        .filter(e -> StringUtils.isNotEmpty(e.name()))
        .filter(e -> e.age() >= minAge)
        .isPresent();
  }
}
