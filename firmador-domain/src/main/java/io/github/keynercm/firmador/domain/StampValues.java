package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valores con los que se completan las variables de los textos del sello.
 *
 * <p>Variables disponibles: {@code {nombre}}, {@code {cedula}}, {@code {fecha}}, {@code {cargo}},
 * {@code {motivo}} y {@code {lugar}}. Una variable sin valor se reemplaza por texto vacío; una
 * variable desconocida es un error de la plantilla.
 *
 * @param holderName nombre del titular, ya en formato para mostrar
 * @param holderId identificación del titular, si se conoce
 * @param signingTime hora de la firma en la zona horaria local
 * @param position cargo, si se indica
 * @param reason motivo de la firma, si se indica
 * @param location lugar de la firma, si se indica
 */
public record StampValues(
    String holderName,
    Optional<String> holderId,
    ZonedDateTime signingTime,
    Optional<String> position,
    Optional<String> reason,
    Optional<String> location) {

  /** Nombres de las variables admitidas. */
  public static final java.util.Set<String> VARIABLES =
      java.util.Set.of("nombre", "cedula", "fecha", "cargo", "motivo", "lugar");

  private static final Pattern VARIABLE = Pattern.compile("\\{([a-z]+)}");
  private static final Pattern ANY_BRACES = Pattern.compile("\\{([^{}]*)}");
  private static final DateTimeFormatter DATE_FORMAT =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);

  /** Valida que no falten datos obligatorios. */
  public StampValues {
    Objects.requireNonNull(holderName, "holderName");
    Objects.requireNonNull(holderId, "holderId");
    Objects.requireNonNull(signingTime, "signingTime");
    Objects.requireNonNull(position, "position");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(location, "location");
  }

  /**
   * Reemplaza las variables de un texto de la plantilla.
   *
   * @param template texto con variables
   * @return texto final
   * @throws IllegalArgumentException si el texto usa una variable desconocida
   */
  public String resolve(String template) {
    Map<String, String> values = asMap();
    Matcher matcher = VARIABLE.matcher(template);
    StringBuilder result = new StringBuilder();
    while (matcher.find()) {
      String name = matcher.group(1);
      if (!values.containsKey(name)) {
        throw new IllegalArgumentException(tr("Variable desconocida en el sello: {%s}", name));
      }
      matcher.appendReplacement(result, Matcher.quoteReplacement(values.get(name)));
    }
    matcher.appendTail(result);
    return result.toString().strip();
  }

  /**
   * Comprueba que un texto solo use variables admitidas.
   *
   * @param template texto con variables
   * @throws IllegalArgumentException si usa una variable desconocida
   */
  public static void requireKnownVariables(String template) {
    // Cualquier texto entre llaves cuenta como variable: así «{Nombre}», «{fecha_hora}» o «{}» se
    // avisan en vez de quedar escritos tal cual en el sello.
    Matcher matcher = ANY_BRACES.matcher(template);
    while (matcher.find()) {
      if (!VARIABLES.contains(matcher.group(1))) {
        throw new IllegalArgumentException(
            tr("Variable desconocida en el sello: {%s}", matcher.group(1)));
      }
    }
  }

  private Map<String, String> asMap() {
    Map<String, String> values = new LinkedHashMap<>();
    values.put("nombre", holderName);
    values.put("cedula", holderId.orElse(""));
    values.put("fecha", DATE_FORMAT.format(signingTime));
    values.put("cargo", position.orElse(""));
    values.put("motivo", reason.orElse(""));
    values.put("lugar", location.orElse(""));
    return values;
  }

  /**
   * Convierte el nombre del certificado (por ejemplo {@code "ANA MARÍA PÉREZ (FIRMA)"}) en un
   * nombre para mostrar ({@code "Ana María Pérez"}).
   *
   * @param certificateName nombre común del certificado
   * @return nombre con mayúsculas iniciales y sin el sufijo del tipo de certificado
   */
  public static String displayName(String certificateName) {
    String withoutSuffix = certificateName.replaceAll("\\s*\\([^)]*\\)\\s*$", "").strip();
    StringBuilder result = new StringBuilder(withoutSuffix.length());
    boolean startOfWord = true;
    for (char character : withoutSuffix.toLowerCase(Locale.ROOT).toCharArray()) {
      result.append(startOfWord ? Character.toTitleCase(character) : character);
      startOfWord = Character.isWhitespace(character) || character == '-';
    }
    return result.toString();
  }

  /**
   * Convierte el número de serie del certificado (por ejemplo {@code "CPF-01-0234-0567"}) en el
   * formato habitual de la cédula ({@code "1-0234-0567"}).
   *
   * @param serialNumber atributo SERIALNUMBER del certificado
   * @return la cédula, o el valor original si no tiene el formato de persona física
   */
  public static String displayId(String serialNumber) {
    Matcher matcher = Pattern.compile("CPF-0?(\\d+)-(\\d{4})-(\\d{4})").matcher(serialNumber);
    return matcher.matches()
        ? matcher.group(1) + "-" + matcher.group(2) + "-" + matcher.group(3)
        : serialNumber;
  }
}
