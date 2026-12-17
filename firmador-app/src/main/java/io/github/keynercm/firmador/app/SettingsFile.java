package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.SettingsStore;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Consumer;

/**
 * Ajustes guardados en {@code ajustes.properties}, en la carpeta de datos del usuario.
 *
 * <p>Un archivo que falta, está dañado o trae un valor inválido no impide abrir el programa: cada
 * valor que no sirve se reemplaza por el de fábrica.
 */
final class SettingsFile implements SettingsStore {

  /** Tamaño máximo que se lee del archivo. */
  static final long MAX_BYTES = 64 * 1024;

  static final String OUTPUT_FOLDER = "carpeta-salida";
  static final String SUFFIX = "sufijo";
  static final String TSA = "tsa";
  static final String THEME = "tema";
  static final String HISTORY = "historial";
  static final String LANGUAGE = "idioma";
  static final String PKCS11_LIBRARY = "libreria-pkcs11";
  static final String PROXY_HOST = "proxy-servidor";
  static final String PROXY_PORT = "proxy-puerto";

  private static final Map<Settings.Theme, String> THEME_NAMES =
      Map.of(
          Settings.Theme.SYSTEM, "sistema",
          Settings.Theme.LIGHT, "claro",
          Settings.Theme.DARK, "oscuro");

  private static final Map<Settings.LanguageChoice, String> LANGUAGE_NAMES =
      Map.of(
          Settings.LanguageChoice.SYSTEM, "sistema",
          Settings.LanguageChoice.SPANISH, "es",
          Settings.LanguageChoice.ENGLISH, "en");

  private final Path file;
  private final Consumer<Settings> apply;
  private volatile Settings current;

  /**
   * Lee los ajustes y los aplica.
   *
   * @param file archivo de ajustes; se crea al guardar por primera vez
   * @param apply aplica unos ajustes a los servicios, por ejemplo la TSA; se llama al iniciar y al
   *     guardar
   */
  SettingsFile(Path file, Consumer<Settings> apply) {
    this.file = Objects.requireNonNull(file, "file");
    this.apply = Objects.requireNonNull(apply, "apply");
    this.current = read(file);
    apply.accept(current);
  }

  @Override
  public Settings current() {
    return current;
  }

  @Override
  public synchronized void save(Settings settings) throws IOException {
    Objects.requireNonNull(settings, "settings");
    Properties properties = new Properties();
    properties.setProperty(OUTPUT_FOLDER, settings.outputFolder().map(String::valueOf).orElse(""));
    properties.setProperty(SUFFIX, settings.signedSuffix());
    properties.setProperty(TSA, settings.timestampAuthority().toString());
    properties.setProperty(THEME, THEME_NAMES.get(settings.theme()));
    properties.setProperty(HISTORY, settings.keepHistory() ? "si" : "no");
    properties.setProperty(LANGUAGE, LANGUAGE_NAMES.get(settings.language()));
    properties.setProperty(
        PKCS11_LIBRARY, settings.pkcs11Library().map(String::valueOf).orElse(""));
    properties.setProperty(PROXY_HOST, settings.proxy().map(Settings.Proxy::host).orElse(""));
    properties.setProperty(
        PROXY_PORT, settings.proxy().map(proxy -> Integer.toString(proxy.port())).orElse(""));
    StringWriter text = new StringWriter();
    properties.store(text, "Ajustes de Firmador Digital");
    Path folder = file.toAbsolutePath().getParent();
    if (folder != null) {
      Files.createDirectories(folder);
    }
    OutputFiles.writeAtomically(file, text.toString().getBytes(StandardCharsets.UTF_8), true);
    apply.accept(settings);
    current = settings;
  }

  /** Lee el archivo; lo que falte o no sirva queda con el valor de fábrica. */
  static Settings read(Path file) {
    Properties properties = new Properties();
    try {
      if (Files.isRegularFile(file)) {
        properties.load(
            new StringReader(
                new String(InputFiles.read(file, MAX_BYTES, ""), StandardCharsets.UTF_8)));
      }
    } catch (IOException | IllegalArgumentException e) {
      // Archivo ilegible o dañado: se usan los valores de fábrica.
      properties.clear();
    }
    Settings defaults = Settings.defaults();
    String suffix = properties.getProperty(SUFFIX, defaults.signedSuffix());
    String tsa = properties.getProperty(TSA, defaults.timestampAuthority().toString()).strip();
    return new Settings(
        absolutePath(properties.getProperty(OUTPUT_FOLDER, "")),
        Settings.suffixProblem(suffix).isEmpty() ? suffix : defaults.signedSuffix(),
        Settings.timestampAuthorityProblem(tsa).isEmpty()
            ? URI.create(tsa)
            : defaults.timestampAuthority(),
        THEME_NAMES.entrySet().stream()
            .filter(entry -> entry.getValue().equals(properties.getProperty(THEME, "")))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElse(defaults.theme()),
        !"no".equals(properties.getProperty(HISTORY, "si")),
        LANGUAGE_NAMES.entrySet().stream()
            .filter(entry -> entry.getValue().equals(properties.getProperty(LANGUAGE, "")))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElse(defaults.language()),
        absolutePath(properties.getProperty(PKCS11_LIBRARY, "")),
        proxy(properties.getProperty(PROXY_HOST, ""), properties.getProperty(PROXY_PORT, "")));
  }

  /** Proxy guardado; uno incompleto o inválido se descarta y las conexiones quedan directas. */
  private static Optional<Settings.Proxy> proxy(String host, String port) {
    if (host.isBlank() || Settings.proxyProblem(host, port).isPresent()) {
      return Optional.empty();
    }
    return Optional.of(new Settings.Proxy(host.strip(), Integer.parseInt(port.strip())));
  }

  private static Optional<Path> absolutePath(String value) {
    if (value.isBlank()) {
      return Optional.empty();
    }
    try {
      Path path = Path.of(value.strip());
      return path.isAbsolute() ? Optional.of(path) : Optional.empty();
    } catch (InvalidPathException e) {
      return Optional.empty();
    }
  }
}
