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
 * Same idea as {@link OptionalVsNullCheckBenchmark}, with the address checked last so that the
 * Optional version is one flat chain. Scores are per employee.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class AddressLastBenchmark {

  /** What the list holds. */
  public enum Scenario {
    EACH_CASE,
    COMBINATIONS,
    MOSTLY_VALID,
    ALL_VALID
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
        };
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int nullChecksAddressLast() {
    return countWithNullChecks();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  public int optionalFlatChain() {
    return countWithFlatChain();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int nullChecksAddressLastWithNoEA() {
    return countWithNullChecks();
  }

  @Benchmark
  @OperationsPerInvocation(SIZE)
  @Fork(value = 2, jvmArgsAppend = NO_EA)
  public int optionalFlatChainWithNoEA() {
    return countWithFlatChain();
  }

  private int countWithNullChecks() {
    int valid = 0;
    for (Employee employee : employees) {
      if (EmployeeValidators.nullChecksAddressLast(employee)) {
        valid++;
      }
    }
    return valid;
  }

  private int countWithFlatChain() {
    int valid = 0;
    for (Employee employee : employees) {
      if (EmployeeValidators.optionalFlatChain(employee)) {
        valid++;
      }
    }
    return valid;
  }
}
