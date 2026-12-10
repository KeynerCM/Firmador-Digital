package io.github.keynercm.firmador.adapter.token;

import java.util.Map;
import java.util.Optional;
import javax.security.auth.x500.X500Principal;

/** Lectura de atributos de un nombre distinguido X.500 en formato RFC 2253. */
final class DistinguishedNames {

  /** OID del atributo serialNumber (X.520), que en Costa Rica lleva la cédula del titular. */
  private static final String SERIAL_NUMBER_OID = "2.5.4.5";

  private DistinguishedNames() {}

  /**
   * Devuelve el primer CN del nombre, sin caracteres de escape.
   *
   * @param principal nombre distinguido
   * @return el nombre común, si existe
   */
  static Optional<String> commonName(X500Principal principal) {
    return attribute(principal.getName(X500Principal.RFC2253), "CN");
  }

  /**
   * Devuelve el atributo SERIALNUMBER, por ejemplo {@code CPF-01-0234-0567}.
   *
   * @param principal nombre distinguido
   * @return el número de serie del titular, si existe
   */
  static Optional<String> serialNumber(X500Principal principal) {
    String name =
        principal.getName(X500Principal.RFC2253, Map.of(SERIAL_NUMBER_OID, "SERIALNUMBER"));
    return attribute(name, "SERIALNUMBER");
  }

  private static Optional<String> attribute(String name, String keyword) {
    String prefix = keyword + "=";
    int start = 0;
    while (start < name.length()) {
      int end = endOfAttribute(name, start);
      String attribute = name.substring(start, end);
      if (attribute.startsWith(prefix)) {
        return Optional.of(unescape(attribute.substring(prefix.length())));
      }
      start = end + 1;
    }
    return Optional.empty();
  }

  private static int endOfAttribute(String name, int start) {
    int index = start;
    while (index < name.length()) {
      char current = name.charAt(index);
      if (current == '\\') {
        index += 2;
      } else if (current == ',' || current == '+') {
        return index;
      } else {
        index++;
      }
    }
    return name.length();
  }

  private static String unescape(String value) {
    StringBuilder result = new StringBuilder(value.length());
    for (int index = 0; index < value.length(); index++) {
      char current = value.charAt(index);
      if (current == '\\' && index + 1 < value.length()) {
        index++;
        result.append(value.charAt(index));
      } else {
        result.append(current);
      }
    }
    return result.toString();
  }
}
