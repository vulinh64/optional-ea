package lab.ea;

import lombok.Getter;

/** One valid employee, its boundary variations, and one case per way a rule can fail. */
@Getter
public enum EmployeeCase {
  VALID(true),
  VALID_NULL_LINE2(true),
  VALID_EMPTY_CITY_NAME(true), // the rule for the city name is "not null", so empty passes
  VALID_AGE_18(true),
  VALID_POSTAL_MIN(true),
  VALID_POSTAL_MAX(true),
  NULL_EMPLOYEE(false),
  NULL_NAME(false),
  EMPTY_NAME(false),
  AGE_17(false),
  NULL_ADDRESS(false),
  NULL_LINE1(false),
  EMPTY_LINE1(false),
  NULL_CITY(false),
  NULL_CITY_NAME(false),
  NULL_POSTAL(false),
  EMPTY_POSTAL(false),
  POSTAL_5_CHARS(false),
  POSTAL_7_CHARS(false),
  POSTAL_BELOW_RANGE(false),
  POSTAL_NOT_NUMERIC(false),
  NULL_EMAIL(false),
  EMPTY_EMAIL(false),
  INVALID_EMAIL(false);

  private final boolean valid;

  EmployeeCase(boolean valid) {
    this.valid = valid;
  }

  /** Builds a new object graph on every call. */
  public Employee create() {
    City.CityBuilder city = City.builder().name("Singapore").postalCode("238801");
    Address.AddressBuilder address = Address.builder().line1("1 Orchard Road").line2("#02-03");
    Employee.EmployeeBuilder employee =
        Employee.builder().name("Alice").age(30).email("alice@example.com");
    switch (this) {
      case VALID -> {
        // the defaults above are already valid
      }
      case VALID_NULL_LINE2 -> address.line2(null);
      case VALID_EMPTY_CITY_NAME -> city.name("");
      case VALID_AGE_18 -> employee.age(18);
      case VALID_POSTAL_MIN -> city.postalCode("100000");
      case VALID_POSTAL_MAX -> city.postalCode("999999");
      case NULL_EMPLOYEE -> {
        return null;
      }
      case NULL_NAME -> employee.name(null);
      case EMPTY_NAME -> employee.name("");
      case AGE_17 -> employee.age(17);
      case NULL_ADDRESS -> {
        return employee.address(null).build();
      }
      case NULL_LINE1 -> address.line1(null);
      case EMPTY_LINE1 -> address.line1("");
      case NULL_CITY -> {
        return employee.address(address.city(null).build()).build();
      }
      case NULL_CITY_NAME -> city.name(null);
      case NULL_POSTAL -> city.postalCode(null);
      case EMPTY_POSTAL -> city.postalCode("");
      case POSTAL_5_CHARS -> city.postalCode("12345");
      case POSTAL_7_CHARS -> city.postalCode("1234567");
      case POSTAL_BELOW_RANGE -> city.postalCode("099999");
      case POSTAL_NOT_NUMERIC -> city.postalCode("12a456");
      case NULL_EMAIL -> employee.email(null);
      case EMPTY_EMAIL -> employee.email("");
      case INVALID_EMAIL -> employee.email("alice.example.com");
    }
    return employee.address(address.city(city.build()).build()).build();
  }
}
