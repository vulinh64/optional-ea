package lab.ea;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EmployeeValidatorsTest {

  @ParameterizedTest
  @EnumSource(EmployeeCase.class)
  void everyValidatorGivesTheExpectedResult(EmployeeCase employeeCase) {
    Employee employee = employeeCase.create();

    assertEquals(employeeCase.isValid(), EmployeeValidators.nullChecks(employee));
    assertEquals(employeeCase.isValid(), EmployeeValidators.optionalChain(employee));
    assertEquals(employeeCase.isValid(), EmployeeValidators.optionalPerField(employee));
    assertEquals(employeeCase.isValid(), EmployeeValidators.nullChecksAddressLast(employee));
    assertEquals(employeeCase.isValid(), EmployeeValidators.optionalFlatChain(employee));
  }

  @Test
  void validatorsAgreeOnEveryCombination() {
    List<Employee> employees = Employees.allCombinations();
    int valid = 0;
    for (Employee employee : employees) {
      boolean expected = EmployeeValidators.nullChecks(employee);
      assertEquals(expected, EmployeeValidators.optionalChain(employee), () -> "" + employee);
      assertEquals(expected, EmployeeValidators.optionalPerField(employee), () -> "" + employee);
      assertEquals(
          expected, EmployeeValidators.nullChecksAddressLast(employee), () -> "" + employee);
      assertEquals(expected, EmployeeValidators.optionalFlatChain(employee), () -> "" + employee);
      if (expected) {
        valid++;
      }
    }

    // null + 3 names x 2 ages x 4 emails x (null address + 3 x 2 lines x (null city + 3 x 8))
    assertEquals(3625, employees.size());
    // 2 line-2 values x 2 non-null city names x 2 in-range postal codes
    assertEquals(8, valid);
  }
}
