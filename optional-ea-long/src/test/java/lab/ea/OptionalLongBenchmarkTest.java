package lab.ea;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.LongStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionalLongBenchmarkTest {

  @ParameterizedTest
  @ValueSource(longs = {0, 1000})
  void allVersionsReturnTheSameSum(long offset) {
    long expected =
        LongStream.range(0, OptionalLongBenchmark.COUNT)
            .map(i -> i % 256)
            .filter(number -> number != 7)
            .map(number -> number + offset)
            .sum();

    OptionalLongBenchmark benchmark = new OptionalLongBenchmark();
    benchmark.offset = offset;

    assertEquals(expected, benchmark.primitive(), "primitive");
    assertEquals(expected, benchmark.nullableLong(), "nullableLong");
    assertEquals(expected, benchmark.optionalOfLong(), "optionalOfLong");
    assertEquals(expected, benchmark.optionalLong(), "optionalLong");
  }
}
