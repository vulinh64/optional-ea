package lab.ea;

import java.util.List;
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
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Validates a list of employees and counts the valid ones. Scores are per employee. Run with {@code
 * -prof gc}: bytes per operation show whether escape analysis removed the Optionals.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class OptionalVsNullCheckBenchmark {

  /** What the list holds. The last three are uniform lists that stop at a known depth. */
  public enum Scenario {
    EACH_CASE,
    COMBINATIONS,
    MOSTLY_VALID,
    /** Runs every rule, including the email parser. */
    ALL_VALID,
    /** Fails on the last rule before the email: the whole object walk without the parser. */
    BAD_POSTAL,
    /** Fails on the first rule. */
    NULL_EMPLOYEE
  }

  private static final int SIZE = 4096;
  private static final String NO_EA = "-XX:-DoEscapeAnalysis";

  @Param public Scenario scenario;

  private List<Employee> employees;

  @Setup
  public void setup() {
    employees =
        switch (scenario) {
          case EACH_CASE -> Employees.eachCase(SIZE);
          case COMBINATIONS -> Employees.combinations(SIZE);
          case MOSTLY_VALID -> Employees.mostlyValid(SIZE);
          case ALL_VALID -> Employees.only(EmployeeCase.VALID, SIZE);
          case BAD_POSTAL -> Employees.only(EmployeeCase.POSTAL_BELOW_RANGE, SIZE);
          case NULL_EMPLOYEE -> Employees.only(EmployeeCase.NULL_EMPLOYEE, SIZE);
        };
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int nullChecks() {
    return countWithNullChecks();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int optionalChain() {
    return countWithOptionalChain();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int optionalPerField() {
    return countWithOptionalPerField();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int nullChecksWithNoEA() {
    return countWithNullChecks();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int optionalChainWithNoEA() {
    return countWithOptionalChain();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int optionalPerFieldWithNoEA() {
    return countWithOptionalPerField();
  }

  // Three separate loops, not one loop taking a Predicate, so the validator call stays direct.

  private int countWithNullChecks() {
    int valid = 0;
    for (Employee employee : employees) {
      if (EmployeeValidators.nullChecks(employee)) {
        valid++;
      }
    }
    return valid;
  }

  private int countWithOptionalChain() {
    int valid = 0;
    for (Employee employee : employees) {
      if (EmployeeValidators.optionalChain(employee)) {
        valid++;
      }
    }
    return valid;
  }

  private int countWithOptionalPerField() {
    int valid = 0;
    for (Employee employee : employees) {
      if (EmployeeValidators.optionalPerField(employee)) {
        valid++;
      }
    }
    return valid;
  }
}
