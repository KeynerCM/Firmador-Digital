package io.github.keynercm.firmador.adapter.token;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import javax.security.auth.x500.X500Principal;

/**
 * Lectura de atributos de un nombre distinguido X.500 en formato RFC 2253.
 *
 * <p>Java escribe con {@code #} y la codificación en hexadecimal los valores que no son texto; un
 * atributo así no se muestra como nombre. Los escapes {@code \XX} del estándar se leen como bytes
 * UTF-8, aunque Java no los produce.
 */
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
        return value(attribute.substring(prefix.length()));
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

  /**
   * Valor de un atributo según RFC 2253: {@code #} seguido de la codificación BER en hexadecimal, o
   * texto con escapes {@code \,} (un carácter) y {@code \C3\B1} (bytes UTF-8 en hexadecimal).
   *
   * @return el texto, o vacío si el valor no es un texto de ASN.1 o está mal formado
   */
  static Optional<String> value(String raw) {
    if (raw.startsWith("#")) {
      return berString(raw.substring(1));
    }
    StringBuilder result = new StringBuilder(raw.length());
    ByteArrayOutputStream utf8 = new ByteArrayOutputStream();
    for (int index = 0; index < raw.length(); index++) {
      char current = raw.charAt(index);
      if (current == '\\' && isHexPair(raw, index + 1)) {
        utf8.write(hexByte(raw, index + 1));
        index += 2;
        continue;
      }
      if (!flush(utf8, result)) {
        return Optional.empty();
      }
      if (current == '\\') {
        if (index + 1 == raw.length()) {
          return Optional.empty(); // una barra suelta al final no escapa nada
        }
        index++;
        result.append(raw.charAt(index));
      } else {
        result.append(current);
      }
    }
    return flush(utf8, result) ? Optional.of(result.toString()) : Optional.empty();
  }

  /** Byte de dos dígitos hexadecimales ya comprobados con {@link #isHexPair(String, int)}. */
  private static int hexByte(String text, int index) {
    return Character.digit(text.charAt(index), 16) << 4
        | Character.digit(text.charAt(index + 1), 16);
  }

  private static boolean isHexPair(String text, int index) {
    return index + 1 < text.length()
        && Character.digit(text.charAt(index), 16) >= 0
        && Character.digit(text.charAt(index + 1), 16) >= 0;
  }

  /** Agrega los bytes UTF-8 pendientes como texto; falso si no son UTF-8 válido. */
  private static boolean flush(ByteArrayOutputStream utf8, StringBuilder result) {
    if (utf8.size() == 0) {
      return true;
    }
    try {
      result.append(
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(utf8.toByteArray())));
    } catch (CharacterCodingException e) {
      return false;
    }
    utf8.reset();
    return true;
  }

  /** Cadena de ASN.1 codificada en DER: solo los tipos de texto que usan los nombres X.500. */
  private static Optional<String> berString(String hex) {
    if (hex.isEmpty() || hex.length() % 2 != 0) {
      return Optional.empty();
    }
    byte[] bytes = new byte[hex.length() / 2];
    for (int index = 0; index < bytes.length; index++) {
      if (!isHexPair(hex, index * 2)) {
        return Optional.empty();
      }
      bytes[index] = (byte) hexByte(hex, index * 2);
    }
    if (bytes.length < 2) {
      return Optional.empty();
    }
    int tag = bytes[0] & 0xff;
    int length = bytes[1] & 0xff;
    int offset = 2;
    if (length > 0x7f) {
      int lengthBytes = length & 0x7f;
      if (lengthBytes == 0 || lengthBytes > 3 || bytes.length < 2 + lengthBytes) {
        return Optional.empty();
      }
      length = 0;
      for (int index = 0; index < lengthBytes; index++) {
        length = (length << 8) | (bytes[2 + index] & 0xff);
      }
      offset += lengthBytes;
    }
    if (offset + length != bytes.length) {
      return Optional.empty();
    }
    Charset charset =
        switch (tag) {
          case 0x0c -> StandardCharsets.UTF_8; // UTF8String
          case 0x12, 0x13, 0x16 -> StandardCharsets.US_ASCII; // Numeric, Printable, IA5String
          case 0x14 -> StandardCharsets.ISO_8859_1; // TeletexString, como lo lee Java
          case 0x1e -> StandardCharsets.UTF_16BE; // BMPString
          default -> null;
        };
    if (charset == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          charset
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes, offset, length))
              .toString());
    } catch (CharacterCodingException e) {
      return Optional.empty();
    }
  }
}
