package io.github.keynercm.firmador.adapter.dss;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Detecta datos al final de un PDF que no forman parte de ninguna revisión.
 *
 * <p>Un guardado incremental malicioso puede agregar objetos al final sin tabla de referencias
 * (<em>incremental saving attack</em>, pdf-insecurity.org). DSS y PDFBox siguen el último {@code
 * startxref} y no los ven, así que la firma sale intacta; un lector que reconstruye el archivo sí
 * podría mostrarlos. Por eso el archivo tiene que terminar exactamente en {@code startxref}, un
 * desplazamiento y {@code %%EOF}, y además:
 *
 * <ul>
 *   <li>el desplazamiento apunta a la tabla de la última revisión, después del {@code %%EOF}
 *       anterior (cerrar lo agregado con el {@code startxref} de una revisión vieja no alcanza). La
 *       excepción es un PDF linearizado sin revisiones agregadas, cuyo último {@code startxref}
 *       apunta a la tabla de la primera página;
 *   <li>si apunta a un objeto, ese objeto es un flujo de referencias ({@code /XRef});
 *   <li>en una revisión agregada con tabla clásica, todo objeto escrito está en la tabla.
 * </ul>
 *
 * <p>Límite: en una revisión agregada con flujo de referencias comprimido no se revisa que todos
 * sus objetos estén registrados.
 */
final class TrailingData {

  private static final byte[] EOF = ascii("%%EOF");
  private static final byte[] STARTXREF = ascii("startxref");
  private static final byte[] XREF = ascii("xref");
  private static final byte[] OBJ = ascii("obj");
  private static final byte[] STREAM = ascii("stream");
  private static final byte[] XREF_TYPE = ascii("/XRef");
  private static final byte[] LINEARIZED = ascii("/Linearized");

  /** Hasta dónde se busca {@code /XRef} en el diccionario de un flujo de referencias. */
  private static final int MAX_DICTIONARY = 64 * 1024;

  /** Entradas que se leen como máximo de la tabla de una revisión agregada. */
  private static final int MAX_TABLE_ENTRIES = 1_000_000;

  private TrailingData() {}

  /**
   * Indica si el archivo no termina como una revisión completa.
   *
   * @param content bytes del PDF
   * @return {@code true} si hay datos después de la última revisión o si falta su cierre
   */
  static boolean present(byte[] content) {
    int keyword = lastIndexOf(content, STARTXREF, content.length);
    if (keyword < 0) {
      return true;
    }
    int position = skipWhitespace(content, keyword + STARTXREF.length);
    long offset = 0;
    int digits = 0;
    while (position < content.length && isDigit(content[position])) {
      offset = offset * 10 + (content[position] - '0');
      if (++digits > 12) {
        return true;
      }
      position++;
    }
    if (digits == 0 || offset >= keyword) {
      return true;
    }
    position = skipWhitespace(content, position);
    if (!startsWith(content, position, EOF)
        || skipWhitespace(content, position + EOF.length) < content.length) {
      return true;
    }
    int at = (int) offset;
    int previousEof = lastIndexOf(content, EOF, keyword);
    boolean ownRevision = previousEof < 0 || at > previousEof;
    if (!ownRevision && !linearizedWithoutUpdates(content, previousEof)) {
      return true;
    }
    if (startsWith(content, at, XREF)) {
      return ownRevision
          && previousEof >= 0
          && unlistedObjects(content, previousEof + EOF.length, at);
    }
    return !isReferenceStream(content, at, keyword);
  }

  /**
   * Un PDF linearizado sin revisiones agregadas tiene dos {@code %%EOF}: el de la primera página y
   * el final, y su último {@code startxref} apunta a la tabla del principio.
   */
  private static boolean linearizedWithoutUpdates(byte[] content, int previousEof) {
    return lastIndexOf(content, EOF, previousEof) < 0
        && indexOf(content, LINEARIZED, 0, Math.min(content.length, 1024)) >= 0;
  }

  /** {@code N G obj} cuyo diccionario declara {@code /XRef} antes de su flujo. */
  private static boolean isReferenceStream(byte[] content, int at, int limit) {
    int position = skipDigits(content, at);
    if (position == at) {
      return false;
    }
    int afterSpace = skipWhitespace(content, position);
    int generation = skipDigits(content, afterSpace);
    if (afterSpace == position || generation == afterSpace) {
      return false;
    }
    int dictionary = skipWhitespace(content, generation);
    if (!startsWith(content, dictionary, OBJ)) {
      return false;
    }
    int end = Math.min(limit, dictionary + MAX_DICTIONARY);
    int stream = indexOf(content, STREAM, dictionary, end);
    if (stream < 0) {
      return false;
    }
    int type = indexOf(content, XREF_TYPE, dictionary, stream);
    return type >= 0 && isDelimiter(content, type + XREF_TYPE.length);
  }

  /**
   * Busca objetos de la revisión agregada (entre el {@code %%EOF} anterior y su tabla) que la tabla
   * no registra.
   */
  private static boolean unlistedObjects(byte[] content, int from, int table) {
    Set<Integer> listed = new HashSet<>();
    if (!readTable(content, table + XREF.length, listed)) {
      return true;
    }
    for (int position = from; position < table; position++) {
      boolean lineStart =
          position == from || content[position - 1] == '\n' || content[position - 1] == '\r';
      if (lineStart && isDigit(content[position]) && isObjectHeader(content, position, table)) {
        if (!listed.contains(position)) {
          return true;
        }
      }
    }
    return false;
  }

  /** Lee las subsecciones de una tabla clásica y guarda los desplazamientos en uso. */
  private static boolean readTable(byte[] content, int from, Set<Integer> listed) {
    int position = skipWhitespace(content, from);
    int entries = 0;
    while (position < content.length && isDigit(content[position])) {
      int afterStart = skipDigits(content, position);
      int countStart = skipWhitespace(content, afterStart);
      int afterCount = skipDigits(content, countStart);
      if (afterStart == position
          || countStart == afterStart
          || afterCount == countStart
          || afterCount - countStart > 7) {
        return false;
      }
      int count = (int) number(content, countStart, afterCount);
      position = skipWhitespace(content, afterCount);
      for (int i = 0; i < count; i++) {
        if (++entries > MAX_TABLE_ENTRIES || position + 18 > content.length) {
          return false;
        }
        // nnnnnnnnnn ggggg n
        long offset = number(content, position, position + 10);
        byte kind = content[position + 17];
        if (offset < 0 || (kind != 'n' && kind != 'f')) {
          return false;
        }
        if (kind == 'n' && offset < Integer.MAX_VALUE) {
          listed.add((int) offset);
        }
        position = skipWhitespace(content, position + 18);
      }
    }
    return true;
  }

  private static boolean isObjectHeader(byte[] content, int at, int limit) {
    int position = skipDigits(content, at);
    if (position >= limit || content[position] != ' ') {
      return false;
    }
    int generation = skipDigits(content, position + 1);
    if (generation == position + 1 || generation >= limit) {
      return false;
    }
    int keyword = skipWhitespace(content, generation);
    return keyword > generation
        && startsWith(content, keyword, OBJ)
        && isDelimiter(content, keyword + OBJ.length);
  }

  private static int skipDigits(byte[] content, int from) {
    int position = from;
    while (position < content.length && isDigit(content[position])) {
      position++;
    }
    return position;
  }

  private static int skipWhitespace(byte[] content, int from) {
    int position = from;
    while (position < content.length && isWhitespace(content[position])) {
      position++;
    }
    return position;
  }

  private static boolean startsWith(byte[] content, int at, byte[] prefix) {
    if (at < 0 || at + prefix.length > content.length) {
      return false;
    }
    for (int j = 0; j < prefix.length; j++) {
      if (content[at + j] != prefix[j]) {
        return false;
      }
    }
    return true;
  }

  private static int indexOf(byte[] content, byte[] value, int from, int to) {
    for (int start = from; start + value.length <= to; start++) {
      if (startsWith(content, start, value)) {
        return start;
      }
    }
    return -1;
  }

  /** Última aparición que empieza antes de {@code before}. */
  private static int lastIndexOf(byte[] content, byte[] value, int before) {
    for (int start = Math.min(before - 1, content.length - value.length); start >= 0; start--) {
      if (startsWith(content, start, value)) {
        return start;
      }
    }
    return -1;
  }

  private static boolean isDigit(byte value) {
    return value >= '0' && value <= '9';
  }

  /** Fin del archivo, espacio en blanco o delimitador de PDF (ISO 32000-1, 7.2.2). */
  private static boolean isDelimiter(byte[] content, int at) {
    if (at >= content.length) {
      return true;
    }
    byte value = content[at];
    return isWhitespace(value) || "()<>[]{}/%".indexOf(value) >= 0;
  }

  /** Espacios en blanco de PDF (ISO 32000-1, 7.2.2). */
  private static boolean isWhitespace(byte value) {
    return value == ' '
        || value == '\n'
        || value == '\r'
        || value == '\t'
        || value == '\f'
        || value == 0;
  }

  private static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }

  /** El número decimal entre las posiciones, o -1 si hay algo que no es un dígito. */
  private static long number(byte[] content, int from, int to) {
    long value = 0;
    for (int position = from; position < to; position++) {
      if (!isDigit(content[position])) {
        return -1;
      }
      value = value * 10 + (content[position] - '0');
    }
    return value;
  }
}
