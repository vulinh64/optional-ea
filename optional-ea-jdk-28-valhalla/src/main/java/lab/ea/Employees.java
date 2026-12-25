package lab.ea;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntFunction;

/** Builds the employee lists. Lists may contain null employees. */
public final class Employees {

  private static final long SEED = 42L;
  private static final String[] NAMES = {null, "", "Alice"};
  private static final int[] AGES = {17, 18};
  private static final String[] EMAILS = {null, "", "alice.example.com", "alice@example.com"};
  private static final String[] LINES_1 = {null, "", "1 Orchard Road"};
  private static final String[] LINES_2 = {null, "#02-03"};
  private static final String[] CITY_NAMES = {null, "", "Singapore"};
  private static final String[] POSTAL_CODES = {
    null, "", "12345", "1234567", "099999", "12a456", "100000", "999999"
  };

  private Employees() {}

  /** Every {@link EmployeeCase} in equal shares. */
  public static List<Employee> eachCase(int size) {
    EmployeeCase[] cases = EmployeeCase.values();
    return shuffled(size, i -> cases[i % cases.length].create());
  }

  /** 90% valid; the rest cycles through the invalid cases. */
  public static List<Employee> mostlyValid(int size) {
    List<EmployeeCase> invalid = new ArrayList<>();
    for (EmployeeCase employeeCase : EmployeeCase.values()) {
      if (!employeeCase.isValid()) {
        invalid.add(employeeCase);
      }
    }
    return shuffled(
        size,
        i ->
            i % 10 == 0
                ? invalid.get(i / 10 % invalid.size()).create()
                : EmployeeCase.VALID.create());
  }

  /** Every combination of field values; repeated from the start if size is larger. */
  public static List<Employee> combinations(int size) {
    List<Employee> all = allCombinations();
    if (size < all.size()) {
      throw new IllegalArgumentException("size must be at least " + all.size());
    }
    return shuffled(size, i -> all.get(i % all.size()));
  }

  /** The same case throughout, as separate objects. */
  public static List<Employee> only(EmployeeCase employeeCase, int size) {
    return shuffled(size, _ -> employeeCase.create());
  }

  /** The cross product of all field values, including null at every level. */
  public static List<Employee> allCombinations() {
    List<Employee> employees = new ArrayList<>();
    employees.add(null);
    List<Address> addresses = allAddresses();
    for (String name : NAMES) {
      for (int age : AGES) {
        for (String email : EMAILS) {
          for (Address address : addresses) {
            employees.add(
                Employee.builder().name(name).age(age).address(address).email(email).build());
          }
        }
      }
    }
    return employees;
  }

  private static List<Address> allAddresses() {
    List<City> cities = new ArrayList<>();
    cities.add(null);
    for (String name : CITY_NAMES) {
      for (String postalCode : POSTAL_CODES) {
        cities.add(City.builder().name(name).postalCode(postalCode).build());
      }
    }
    List<Address> addresses = new ArrayList<>();
    addresses.add(null);
    for (String line1 : LINES_1) {
      for (String line2 : LINES_2) {
        for (City city : cities) {
          addresses.add(Address.builder().line1(line1).line2(line2).city(city).build());
        }
      }
    }
    return addresses;
  }

  private static List<Employee> shuffled(int size, IntFunction<Employee> factory) {
    List<Employee> employees = new ArrayList<>(size);
    for (int i = 0; i < size; i++) {
      employees.add(factory.apply(i));
    }
    Collections.shuffle(employees, new Random(SEED));
    return employees;
  }
}
