package lab.ea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CapturingLambdaBenchmarkTest {

  @Test
  void bothVersionsAgreeOnEveryCombination() {
    for (Employee employee : Employees.allCombinations()) {
      assertEquals(
          CapturingLambdaBenchmark.isNamedAdult(employee),
          CapturingLambdaBenchmark.isNamedAdult(employee, 18),
          () -> "Different results for " + employee);
    }
    assertTrue(CapturingLambdaBenchmark.isNamedAdult(EmployeeCase.VALID.create()));
  }
}
