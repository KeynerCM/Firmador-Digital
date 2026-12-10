package io.github.keynercm.firmador.adapter.token;

import java.util.Optional;
import javax.security.auth.x500.X500Principal;

/** Lectura del nombre común (CN) de un nombre distinguido X.500 en formato RFC 2253. */
final class DistinguishedNames {

  private static final String CN_PREFIX = "CN=";

  private DistinguishedNames() {}

  /**
   * Devuelve el primer CN del nombre, sin caracteres de escape.
   *
   * @param principal nombre distinguido
   * @return el nombre común, si existe
   */
  static Optional<String> commonName(X500Principal principal) {
    String name = principal.getName(X500Principal.RFC2253);
    int start = 0;
    while (start < name.length()) {
      int end = endOfAttribute(name, start);
      String attribute = name.substring(start, end);
      if (attribute.startsWith(CN_PREFIX)) {
        return Optional.of(unescape(attribute.substring(CN_PREFIX.length())));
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
