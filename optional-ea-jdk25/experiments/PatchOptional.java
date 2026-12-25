// Builds three versions of the running JDK's java.util.Optional, for --patch-module. Used by
// run-patched-optional.sh. The source comes from the JDK's own src.zip.
//
//   control      unchanged, to show that patching alone doesn't move the results
//   filter       filter always returns a new Optional
//   of-nullable  ofNullable always returns a new Optional
//
// This is a compact source file (JEP 512, JDK 25): no class, an instance main method, and java.base
// imported automatically. Run it with: java PatchOptional.java <output directory>

final String FILTER_BODY =
    """
            if (isEmpty()) {
                return this;
            } else {
                return predicate.test(value) ? this : empty();
            }
    """;

final String FILTER_ALWAYS_NEW =
    """
            T kept = value != null && predicate.test(value) ? value : null;
            return new Optional<>(kept);
    """;

final String OF_NULLABLE_BODY =
    """
            return value == null ? (Optional<T>) EMPTY
                                 : new Optional<>(value);
    """;

final String OF_NULLABLE_ALWAYS_NEW =
    """
            return new Optional<>(value);
    """;

final Path javaHome = Path.of(System.getProperty("java.home"));

/** Writes the classes to {@code <output directory>/<version>/classes}. */
void main(String[] args) throws IOException, InterruptedException {
  if (args.length != 1) {
    throw new IllegalArgumentException("Usage: java PatchOptional.java <output directory>");
  }
  Path output = Path.of(args[0]);
  String source = readOptionalSource();

  compile(output.resolve("control"), source);
  compile(output.resolve("filter"), replaceOnce(source, FILTER_BODY, FILTER_ALWAYS_NEW));
  compile(
      output.resolve("of-nullable"),
      replaceOnce(source, OF_NULLABLE_BODY, OF_NULLABLE_ALWAYS_NEW));
}

String readOptionalSource() throws IOException {
  try (ZipFile zip = new ZipFile(javaHome.resolve("lib/src.zip").toFile());
      InputStream in = zip.getInputStream(zip.getEntry("java.base/java/util/Optional.java"))) {
    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
  }
}

/** Fails if the JDK's source isn't what this experiment expects, rather than patching nothing. */
String replaceOnce(String source, String target, String replacement) {
  int index = source.indexOf(target);
  if (index < 0 || source.indexOf(target, index + 1) >= 0) {
    throw new IllegalStateException("Expected exactly one match in Optional.java for:\n" + target);
  }
  return source.replace(target, replacement);
}

void compile(Path directory, String source) throws IOException, InterruptedException {
  Path sources = directory.resolve("src");
  Path file = sources.resolve("java/util/Optional.java");
  Files.createDirectories(file.getParent());
  Files.writeString(file, source);

  int exitCode =
      new ProcessBuilder(
              javaHome.resolve("bin/javac").toString(),
              "--patch-module",
              "java.base=" + sources,
              "-d",
              directory.resolve("classes").toString(),
              file.toString())
          .inheritIO()
          .start()
          .waitFor();
  if (exitCode != 0) {
    throw new IllegalStateException("javac failed for " + directory);
  }
}
