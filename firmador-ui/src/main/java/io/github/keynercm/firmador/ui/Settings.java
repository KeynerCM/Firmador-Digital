package io.github.keynercm.firmador.ui;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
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
 */
public record Settings(
    Optional<Path> outputFolder,
    String signedSuffix,
    URI timestampAuthority,
    Theme theme,
    boolean keepHistory) {

  /** Sufijo predeterminado de los documentos firmados. */
  public static final String DEFAULT_SUFFIX = "-firmado";

  /** TSA del Sistema Nacional de Pagos Electrónicos (BCCR), la predeterminada. */
  public static final URI SINPE_TSA = URI.create("http://tsa.sinpe.fi.cr/tsaHttp/");

  /** Largo máximo del sufijo. */
  public static final int MAX_SUFFIX_LENGTH = 40;

  /** Largo máximo de la dirección de la TSA. */
  public static final int MAX_TSA_LENGTH = 2048;

  /** Tema de colores de la ventana. */
  public enum Theme {
    /** Sigue el modo claro u oscuro del sistema operativo. */
    SYSTEM,
    /** Siempre claro. */
    LIGHT,
    /** Siempre oscuro. */
    DARK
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
    if (outputFolder.isPresent() && !outputFolder.get().isAbsolute()) {
      throw new IllegalArgumentException("La carpeta de salida debe ser una ruta completa");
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
   * {@return los ajustes de fábrica: junto al original, «-firmado», TSA SINPE, tema del sistema e
   * historial activado}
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
          "Escriba un sufijo; sin él, el firmado tendría el mismo nombre que el" + " original.");
    }
    if (suffix.length() > MAX_SUFFIX_LENGTH) {
      return Optional.of("El sufijo puede tener hasta " + MAX_SUFFIX_LENGTH + " caracteres.");
    }
    for (int index = 0; index < suffix.length(); index++) {
      char character = suffix.charAt(index);
      if (!Character.isLetterOrDigit(character) && " -_.()".indexOf(character) < 0) {
        return Optional.of(
            "El sufijo solo puede tener letras, números, espacios, guiones, guion"
                + " bajo, puntos y paréntesis.");
      }
    }
    if (suffix.startsWith(" ") || suffix.endsWith(" ") || suffix.endsWith(".")) {
      return Optional.of(
          "El sufijo no puede empezar ni terminar con un espacio, ni terminar en" + " punto.");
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
      return Optional.of("Escriba la dirección de la TSA.");
    }
    if (address.length() > MAX_TSA_LENGTH) {
      return Optional.of("La dirección de la TSA es demasiado larga.");
    }
    URI uri;
    try {
      uri = new URI(address.strip());
    } catch (URISyntaxException e) {
      return Optional.of("La dirección de la TSA no es válida.");
    }
    String scheme = String.valueOf(uri.getScheme());
    if (!scheme.equals("http") && !scheme.equals("https")) {
      return Optional.of("La dirección de la TSA debe empezar con http:// o https://");
    }
    if (uri.getHost() == null || uri.getHost().isBlank()) {
      return Optional.of("La dirección de la TSA no indica el servidor.");
    }
    if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
      return Optional.of("La dirección de la TSA no puede llevar usuario, contraseña ni #.");
    }
    return Optional.empty();
  }
}
