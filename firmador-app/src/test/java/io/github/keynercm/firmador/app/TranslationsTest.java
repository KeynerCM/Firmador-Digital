package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Revisa las traducciones al inglés de cada módulo.
 *
 * <p>Los textos se escriben en español dentro de {@code tr("…")} o {@code translatable("…")} y ese
 * texto es la clave en el {@code messages_en.properties} del módulo. Esta prueba lee el código
 * fuente y exige que cada texto tenga su traducción, que el archivo no tenga traducciones que ya no
 * se usan y que los datos ({@code %s}, {@code %d}) coincidan.
 */
class TranslationsTest {

  /** Llamadas a revisar: el texto tiene que ser un literal (o literales unidos con +). */
  private static final Pattern CALL = Pattern.compile("(?<![\\w$])(tr|translatable)\\s*\\(");

  /** Especificadores de formato de {@link String#format}. */
  private static final Pattern FORMAT =
      Pattern.compile("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?([a-zA-Z%])");

  record Module(String directory, String bundle) {
    @Override
    public String toString() {
      return directory;
    }
  }

  static Stream<Module> modules() {
    return Stream.of(
        module("firmador-domain", "domain"),
        module("firmador-application", "application"),
        module("firmador-adapter-dss", "adapter/dss"),
        module("firmador-adapter-pdfbox", "adapter/pdfbox"),
        module("firmador-adapter-infra", "adapter/infra"),
        module("firmador-adapter-token", "adapter/token"),
        module("firmador-ui", "ui/i18n"),
        module("firmador-app", "app"));
  }

  private static Module module(String directory, String packagePath) {
    return new Module(
        directory, "io/github/keynercm/firmador/" + packagePath + "/messages_en.properties");
  }

  @ParameterizedTest
  @MethodSource("modules")
  void everyTextHasItsEnglishTranslation(Module module) throws IOException {
    Path root = Path.of("..", module.directory()).normalize();
    Map<String, String> texts = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    try (Stream<Path> files = Files.walk(root.resolve("src/main/java"))) {
      for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        collect(file, texts, problems);
      }
    }
    Properties english = new Properties();
    try (Reader reader =
        Files.newBufferedReader(
            root.resolve("src/main/resources").resolve(module.bundle()), StandardCharsets.UTF_8)) {
      english.load(reader);
    }

    for (Map.Entry<String, String> text : texts.entrySet()) {
      String translation = english.getProperty(text.getKey());
      if (translation == null || translation.isBlank()) {
        problems.add("Falta traducir (" + text.getValue() + "): " + text.getKey());
      } else if (!formats(text.getKey()).equals(formats(translation))) {
        problems.add("Los datos no coinciden: " + text.getKey() + " → " + translation);
      }
    }
    Set<String> unused = new TreeSet<>(english.stringPropertyNames());
    unused.removeAll(texts.keySet());
    unused.forEach(key -> problems.add("Traducción que ya no se usa: " + key));

    assertThat(problems).as("traducciones de %s", module).isEmpty();
  }

  /** Reúne los textos de un archivo, sin mirar los comentarios. */
  private static void collect(Path file, Map<String, String> texts, List<String> problems)
      throws IOException {
    String code = withoutComments(Files.readString(file, StandardCharsets.UTF_8));
    Matcher call = CALL.matcher(code);
    while (call.find()) {
      String before = code.substring(Math.max(0, call.start() - 20), call.start());
      if (before.matches("(?s).*\\bString\\s+$")) {
        continue; // La declaración del método.
      }
      String location = file.getFileName() + ":" + line(code, call.start());
      String text = literal(code, call.end());
      if (text == null) {
        problems.add("El texto no es un literal en " + location);
      } else {
        texts.putIfAbsent(text, location);
      }
    }
  }

  /** Lee uno o más literales unidos con + desde la posición dada; null si no es un literal. */
  private static String literal(String code, int start) {
    StringBuilder text = new StringBuilder();
    int index = skipSpaces(code, start);
    boolean expectLiteral = true;
    while (index < code.length()) {
      char character = code.charAt(index);
      if (expectLiteral) {
        if (character != '"') {
          return null;
        }
        index++;
        while (code.charAt(index) != '"') {
          if (code.charAt(index) == '\\') {
            index++;
            text.append(unescape(code.charAt(index)));
          } else {
            text.append(code.charAt(index));
          }
          index++;
        }
        index = skipSpaces(code, index + 1);
        expectLiteral = false;
      } else if (character == '+') {
        index = skipSpaces(code, index + 1);
        expectLiteral = true;
      } else {
        return character == ',' || character == ')' ? text.toString() : null;
      }
    }
    return null;
  }

  private static char unescape(char escaped) {
    return switch (escaped) {
      case 'n' -> '\n';
      case 't' -> '\t';
      default -> escaped;
    };
  }

  private static int skipSpaces(String code, int index) {
    int position = index;
    while (position < code.length() && Character.isWhitespace(code.charAt(position))) {
      position++;
    }
    return position;
  }

  private static int line(String code, int index) {
    return (int) code.substring(0, index).chars().filter(character -> character == '\n').count()
        + 1;
  }

  /** Cambia los comentarios por espacios y conserva los saltos de línea y los literales. */
  private static String withoutComments(String code) {
    StringBuilder result = new StringBuilder(code.length());
    int index = 0;
    while (index < code.length()) {
      char character = code.charAt(index);
      if (character == '"' || character == '\'') {
        int end = index + 1;
        while (code.charAt(end) != character) {
          end += code.charAt(end) == '\\' ? 2 : 1;
        }
        result.append(code, index, end + 1);
        index = end + 1;
      } else if (code.startsWith("//", index)) {
        int end = code.indexOf('\n', index);
        index = end < 0 ? code.length() : end;
      } else if (code.startsWith("/*", index)) {
        int end = code.indexOf("*/", index + 2) + 2;
        code.substring(index, end).chars().filter(c -> c == '\n').forEach(c -> result.append('\n'));
        index = end;
      } else {
        result.append(character);
        index++;
      }
    }
    return result.toString();
  }

  private static Set<String> formats(String text) {
    Set<String> found = new LinkedHashSet<>();
    Matcher matcher = FORMAT.matcher(text);
    int position = 0;
    while (matcher.find()) {
      if (matcher.group(3).equals("%") || matcher.group(3).equals("n")) {
        continue;
      }
      String index = matcher.group(1) == null ? String.valueOf(++position) + "$" : matcher.group(1);
      found.add(index + matcher.group(3));
    }
    return new TreeSet<>(found);
  }
}
