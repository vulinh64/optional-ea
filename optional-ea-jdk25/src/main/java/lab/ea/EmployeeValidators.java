package lab.ea;

import com.sanctionco.jmail.JMail;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;

/**
 * The same validation written three ways. All three apply the same rules in the same order and stop
 * at the first failure, so they differ only in how they walk the nested object.
 */
public final class EmployeeValidators {

  private static final int MIN_AGE = 18;
  private static final int POSTAL_CODE_LENGTH = 6;

  private EmployeeValidators() {}

  /** Traditional null checks. */
  public static boolean nullChecks(Employee employee) {
    if (employee == null || StringUtils.isEmpty(employee.name()) || employee.age() < MIN_AGE) {
      return false;
    }
    Address address = employee.address();
    if (address == null || StringUtils.isEmpty(address.line1())) {
      return false;
    }
    City city = address.city();
    if (city == null || city.name() == null || !isValidPostalCode(city.postalCode())) {
      return false;
    }
    return JMail.isValid(employee.email());
  }

  /** One Optional chain per object: employee, with a nested chain for address and city. */
  public static boolean optionalChain(Employee employee) {
    return Optional.ofNullable(employee)
        .filter(e -> StringUtils.isNotEmpty(e.name()))
        .filter(e -> e.age() >= MIN_AGE)
        .filter(
            e ->
                Optional.ofNullable(e.address())
                    .filter(a -> StringUtils.isNotEmpty(a.line1()))
                    .map(Address::city)
                    .filter(c -> c.name() != null)
                    .filter(c -> isValidPostalCode(c.postalCode()))
                    .isPresent())
        .filter(e -> JMail.isValid(e.email()))
        .isPresent();
  }

  /**
   * A new Optional chain from the root for every field, as often seen in real code. The repeated
   * {@code ofNullable} is deliberate, although only the first call can see a null employee.
   */
  public static boolean optionalPerField(Employee employee) {
    return Optional.ofNullable(employee)
            .map(Employee::name)
            .filter(StringUtils::isNotEmpty)
            .isPresent()
        && Optional.ofNullable(employee)
            .map(Employee::age)
            .filter(age -> age >= MIN_AGE)
            .isPresent()
        && Optional.ofNullable(employee)
            .map(Employee::address)
            .map(Address::line1)
            .filter(StringUtils::isNotEmpty)
            .isPresent()
        && Optional.ofNullable(employee)
            .map(Employee::address)
            .map(Address::city)
            .map(City::name)
            .isPresent()
        && Optional.ofNullable(employee)
            .map(Employee::address)
            .map(Address::city)
            .map(City::postalCode)
            .filter(EmployeeValidators::isValidPostalCode)
            .isPresent()
        && Optional.ofNullable(employee)
            .map(Employee::email)
            .filter(JMail::isValid)
            .isPresent();
  }

  /** {@link #nullChecks} with the address moved last, to compare with {@link #optionalFlatChain}. */
  public static boolean nullChecksAddressLast(Employee employee) {
    if (employee == null
        || StringUtils.isEmpty(employee.name())
        || employee.age() < MIN_AGE
        || !JMail.isValid(employee.email())) {
      return false;
    }
    Address address = employee.address();
    if (address == null || StringUtils.isEmpty(address.line1())) {
      return false;
    }
    City city = address.city();
    return city != null && city.name() != null && isValidPostalCode(city.postalCode());
  }

  /**
   * One flat Optional chain. Every employee field is checked before {@code map} moves on to the
   * address, so nothing has to be nested. The price is that the email, by far the slowest check,
   * now runs before the cheap address checks.
   */
  public static boolean optionalFlatChain(Employee employee) {
    return Optional.ofNullable(employee)
        .filter(e -> StringUtils.isNotEmpty(e.name()))
        .filter(e -> e.age() >= MIN_AGE)
        .filter(e -> JMail.isValid(e.email()))
        .map(Employee::address)
        .filter(a -> StringUtils.isNotEmpty(a.line1()))
        .map(Address::city)
        .filter(c -> c.name() != null)
        .filter(c -> isValidPostalCode(c.postalCode()))
        .isPresent();
  }

  /**
   * 100000 to 999999: six ASCII digits, the first not zero. Checked by character rather than with
   * {@code Integer.parseInt}, whose exception on bad input would swamp the measurement.
   */
  private static boolean isValidPostalCode(String postalCode) {
    if (postalCode == null
        || postalCode.length() != POSTAL_CODE_LENGTH
        || postalCode.charAt(0) == '0') {
      return false;
    }
    for (int i = 0; i < POSTAL_CODE_LENGTH; i++) {
      char c = postalCode.charAt(i);
      if (c < '0' || c > '9') {
        return false;
      }
    }
    return true;
  }
}
