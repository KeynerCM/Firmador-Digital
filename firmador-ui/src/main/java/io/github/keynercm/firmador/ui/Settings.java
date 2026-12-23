package io.github.keynercm.firmador.ui;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.i18n.Language;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Ajustes del usuario para la aplicación de escritorio (RF-10).
 *
 * @param outputFolder carpeta donde se guardan los firmados; vacía para guardarlos junto al
 *     original
 * @param signedSuffix texto que se agrega al nombre del firmado, antes de {@code .pdf}
 * @param timestampAuthority dirección de la autoridad de sellado de tiempo (TSA)
 * @param theme tema de colores
 * @param keepHistory si se anota cada firma en el historial local
 * @param language idioma de la interfaz
 * @param pkcs11Library librería PKCS#11 del controlador de la tarjeta; vacía para usar el almacén
 *     de certificados de Windows
 * @param proxy proxy HTTP para las consultas de red; vacío para conectarse directamente
 */
public record Settings(
    Optional<Path> outputFolder,
    String signedSuffix,
    URI timestampAuthority,
    Theme theme,
    boolean keepHistory,
    LanguageChoice language,
    Optional<Path> pkcs11Library,
    Optional<Proxy> proxy) {

  /** Sufijo predeterminado de los documentos firmados. */
  public static final String DEFAULT_SUFFIX = "-firmado";

  /** TSA del Sistema Nacional de Pagos Electrónicos (BCCR), la predeterminada. */
  public static final URI SINPE_TSA = URI.create("http://tsa.sinpe.fi.cr/tsaHttp/");

  /** Largo máximo del sufijo. */
  public static final int MAX_SUFFIX_LENGTH = 40;

  /** Largo máximo de la dirección de la TSA. */
  public static final int MAX_TSA_LENGTH = 2048;

  /** Largo máximo del nombre del servidor proxy (RFC 1035). */
  public static final int MAX_PROXY_HOST_LENGTH = 253;

  /**
   * Proxy HTTP por el que salen las consultas de red (TSA, OCSP, CRL y certificados de emisores).
   *
   * @param host nombre o dirección IP del servidor
   * @param port puerto, de 1 a 65535
   */
  public record Proxy(String host, int port) {

    /**
     * Valida el servidor y el puerto.
     *
     * @throws IllegalArgumentException si no son válidos
     */
    public Proxy {
      Objects.requireNonNull(host, "host");
      proxyProblem(host, Integer.toString(port))
          .ifPresent(problem -> {
            throw new IllegalArgumentException(problem);
          });
    }

    @Override
    public String toString() {
      return host + ":" + port;
    }
  }

  /** Tema de colores de la ventana. */
  public enum Theme {
    /** Sigue el modo claro u oscuro del sistema operativo. */
    SYSTEM,
    /** Siempre claro. */
    LIGHT,
    /** Siempre oscuro. */
    DARK
  }

  /** Idioma de la interfaz. */
  public enum LanguageChoice {
    /** El del sistema operativo: español si el sistema está en español; si no, inglés. */
    SYSTEM,
    /** Siempre español. */
    SPANISH,
    /** Siempre inglés. */
    ENGLISH;

    /**
     * Idioma que corresponde a esta elección.
     *
     * @param system configuración regional del sistema
     * @return el idioma
     */
    public Language resolve(Locale system) {
      return switch (this) {
        case SYSTEM -> Language.of(system);
        case SPANISH -> Language.SPANISH;
        case ENGLISH -> Language.ENGLISH;
      };
    }
  }

  /**
   * Valida los ajustes.
   *
   * @throws IllegalArgumentException si la carpeta no es absoluta, o el sufijo o la TSA no son
   *     válidos
   */
  public Settings {
    Objects.requireNonNull(outputFolder, "outputFolder");
    Objects.requireNonNull(signedSuffix, "signedSuffix");
    Objects.requireNonNull(timestampAuthority, "timestampAuthority");
    Objects.requireNonNull(theme, "theme");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(pkcs11Library, "pkcs11Library");
    Objects.requireNonNull(proxy, "proxy");
    if (pkcs11Library.isPresent() && !pkcs11Library.get().isAbsolute()) {
      throw new IllegalArgumentException(
          tr("La librería PKCS#11 debe indicarse con su ruta completa"));
    }
    if (outputFolder.isPresent() && !outputFolder.get().isAbsolute()) {
      throw new IllegalArgumentException(tr("La carpeta de salida debe ser una ruta completa"));
    }
    suffixProblem(signedSuffix)
        .ifPresent(problem -> {
          throw new IllegalArgumentException(problem);
        });
    timestampAuthorityProblem(timestampAuthority.toString())
        .ifPresent(problem -> {
          throw new IllegalArgumentException(problem);
        });
  }

  /**
   * Ajustes con el historial activado.
   *
   * @param outputFolder carpeta de los firmados; vacía para guardarlos junto al original
   * @param signedSuffix sufijo del nombre del firmado
   * @param timestampAuthority dirección de la TSA
   * @param theme tema de colores
   */
  public Settings(
      Optional<Path> outputFolder, String signedSuffix, URI timestampAuthority, Theme theme) {
    this(outputFolder, signedSuffix, timestampAuthority, theme, true);
  }

  /**
   * Ajustes con el idioma del sistema.
   *
   * @param outputFolder carpeta de los firmados; vacía para guardarlos junto al original
   * @param signedSuffix sufijo del nombre del firmado
   * @param timestampAuthority dirección de la TSA
   * @param theme tema de colores
   * @param keepHistory si se anota cada firma en el historial
   */
  public Settings(
      Optional<Path> outputFolder,
      String signedSuffix,
      URI timestampAuthority,
      Theme theme,
      boolean keepHistory) {
    this(outputFolder, signedSuffix, timestampAuthority, theme, keepHistory, LanguageChoice.SYSTEM);
  }

  /**
   * Ajustes sin librería PKCS#11: en Windows se usa el almacén de certificados.
   *
   * @param outputFolder carpeta de los firmados; vacía para guardarlos junto al original
   * @param signedSuffix sufijo del nombre del firmado
   * @param timestampAuthority dirección de la TSA
   * @param theme tema de colores
   * @param keepHistory si se anota cada firma en el historial
   * @param language idioma de la interfaz
   */
  public Settings(
      Optional<Path> outputFolder,
      String signedSuffix,
      URI timestampAuthority,
      Theme theme,
      boolean keepHistory,
      LanguageChoice language) {
    this(
        outputFolder,
        signedSuffix,
        timestampAuthority,
        theme,
        keepHistory,
        language,
        Optional.empty());
  }

  /**
   * Ajustes sin proxy: las consultas de red se hacen directamente.
   *
   * @param outputFolder carpeta de los firmados; vacía para guardarlos junto al original
   * @param signedSuffix sufijo del nombre del firmado
   * @param timestampAuthority dirección de la TSA
   * @param theme tema de colores
   * @param keepHistory si se anota cada firma en el historial
   * @param language idioma de la interfaz
   * @param pkcs11Library librería PKCS#11; vacía para usar el almacén de Windows
   */
  public Settings(
      Optional<Path> outputFolder,
      String signedSuffix,
      URI timestampAuthority,
      Theme theme,
      boolean keepHistory,
      LanguageChoice language,
      Optional<Path> pkcs11Library) {
    this(
        outputFolder,
        signedSuffix,
        timestampAuthority,
        theme,
        keepHistory,
        language,
        pkcs11Library,
        Optional.empty());
  }

  /**
   * {@return los ajustes de fábrica: junto al original, «-firmado», TSA SINPE, tema e idioma del
   * sistema, historial activado y sin proxy}
   */
  public static Settings defaults() {
    return new Settings(Optional.empty(), DEFAULT_SUFFIX, SINPE_TSA, Theme.SYSTEM);
  }

  /** {@return si la TSA es la SINPE} */
  public boolean usesSinpeTimestamps() {
    return timestampAuthority.equals(SINPE_TSA);
  }

  /**
   * Explica por qué un sufijo no sirve para nombrar archivos.
   *
   * @param suffix sufijo propuesto
   * @return el problema, o vacío si el sufijo sirve
   */
  public static Optional<String> suffixProblem(String suffix) {
    if (suffix == null || suffix.isBlank()) {
      return Optional.of(
          tr(
              "Escriba un sufijo; sin él, el firmado tendría el mismo nombre que el"
                  + " original."));
    }
    if (suffix.length() > MAX_SUFFIX_LENGTH) {
      return Optional.of(tr("El sufijo puede tener hasta %d caracteres.", MAX_SUFFIX_LENGTH));
    }
    for (int index = 0; index < suffix.length(); index++) {
      char character = suffix.charAt(index);
      if (!Character.isLetterOrDigit(character) && " -_.()".indexOf(character) < 0) {
        return Optional.of(
            tr(
                "El sufijo solo puede tener letras, números, espacios, guiones, guion"
                    + " bajo, puntos y paréntesis."));
      }
    }
    if (suffix.startsWith(" ") || suffix.endsWith(" ") || suffix.endsWith(".")) {
      return Optional.of(
          tr("El sufijo no puede empezar ni terminar con un espacio, ni terminar en" + " punto."));
    }
    return Optional.empty();
  }

  /**
   * Explica por qué una dirección no sirve como TSA.
   *
   * @param address dirección propuesta
   * @return el problema, o vacío si la dirección sirve
   */
  public static Optional<String> timestampAuthorityProblem(String address) {
    if (address == null || address.isBlank()) {
      return Optional.of(tr("Escriba la dirección de la TSA."));
    }
    if (address.length() > MAX_TSA_LENGTH) {
      return Optional.of(tr("La dirección de la TSA es demasiado larga."));
    }
    URI uri;
    try {
      uri = new URI(address.strip());
    } catch (URISyntaxException e) {
      return Optional.of(tr("La dirección de la TSA no es válida."));
    }
    String scheme = String.valueOf(uri.getScheme());
    if (!scheme.equals("http") && !scheme.equals("https")) {
      return Optional.of(tr("La dirección de la TSA debe empezar con http:// o https://"));
    }
    if (uri.getHost() == null || uri.getHost().isBlank()) {
      return Optional.of(tr("La dirección de la TSA no indica el servidor."));
    }
    if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
      return Optional.of(tr("La dirección de la TSA no puede llevar usuario, contraseña ni #."));
    }
    return Optional.empty();
  }

  /**
   * Explica por qué un servidor y un puerto no sirven como proxy.
   *
   * @param host nombre o dirección IP propuestos
   * @param port puerto propuesto, como texto
   * @return el problema, o vacío si sirven
   */
  public static Optional<String> proxyProblem(String host, String port) {
    String name = host == null ? "" : host.strip();
    if (name.isEmpty()) {
      return Optional.of(tr("Escriba el servidor proxy."));
    }
    if (name.length() > MAX_PROXY_HOST_LENGTH || !isHostName(name)) {
      return Optional.of(
          tr(
              "Escriba solo el nombre o la dirección IP del proxy, sin http:// ni el puerto (por"
                  + " ejemplo, proxy.empresa.cr)."));
    }
    int value = portNumber(port);
    if (value < 1 || value > 65_535) {
      return Optional.of(tr("El puerto del proxy debe ser un número entre 1 y 65535."));
    }
    return Optional.empty();
  }

  /**
   * Proxy con un servidor y un puerto escritos por el usuario.
   *
   * @param host nombre o dirección IP propuestos
   * @param port puerto propuesto, como texto
   * @return el proxy, o vacío si alguno de los dos no sirve
   */
  public static Optional<Proxy> proxyOf(String host, String port) {
    if (proxyProblem(host, port).isPresent()) {
      return Optional.empty();
    }
    return Optional.of(new Proxy(host.strip(), portNumber(port)));
  }

  /** Puerto escrito como hasta cinco dígitos, o -1 si el texto no lo es. */
  private static int portNumber(String port) {
    String number = port == null ? "" : port.strip();
    if (number.isEmpty() || number.length() > 5 || !number.chars().allMatch(Settings::isDigit)) {
      return -1;
    }
    try {
      return Integer.parseInt(number);
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  /** Letras, dígitos, puntos y guiones, o una dirección IPv6 sin corchetes. */
  private static boolean isHostName(String host) {
    boolean ipv6 = host.indexOf(':') >= 0;
    return host.chars()
        .allMatch(character ->
            ipv6
                ? Character.digit(character, 16) >= 0 || character == ':' || character == '.'
                : (character >= 'a' && character <= 'z')
                    || (character >= 'A' && character <= 'Z')
                    || isDigit(character)
                    || character == '.'
                    || character == '-');
  }

  private static boolean isDigit(int character) {
    return character >= '0' && character <= '9';
  }
}
