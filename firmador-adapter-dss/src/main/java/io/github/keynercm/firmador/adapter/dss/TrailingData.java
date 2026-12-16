package io.github.keynercm.firmador.adapter.dss;

import java.nio.charset.StandardCharsets;

/**
 * Detecta datos al final de un PDF que no forman parte de ninguna revisión.
 *
 * <p>Un guardado incremental malicioso puede agregar objetos al final sin tabla de referencias
 * (<em>incremental saving attack</em>, pdf-insecurity.org). DSS y PDFBox siguen el último {@code
 * startxref} y no los ven, así que la firma sale intacta; un lector que reconstruye el archivo sí
 * podría mostrarlos. Cerrar esos objetos con otro {@code %%EOF} no alcanza para esconderlos: el
 * archivo tiene que terminar exactamente en {@code startxref}, el desplazamiento de una tabla o de
 * un flujo de referencias anterior y {@code %%EOF}.
 */
final class TrailingData {

  private static final byte[] EOF = "%%EOF".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] STARTXREF = "startxref".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] XREF = "xref".getBytes(StandardCharsets.US_ASCII);

  private TrailingData() {}

  /**
   * Indica si el archivo no termina como una revisión completa.
   *
   * @param content bytes del PDF
   * @return {@code true} si hay datos después de la última revisión o si falta su cierre
   */
  static boolean present(byte[] content) {
    int keyword = lastIndexOf(content, STARTXREF);
    if (keyword < 0) {
      return true;
    }
    int position = skipWhitespace(content, keyword + STARTXREF.length);
    long offset = 0;
    int digits = 0;
    while (position < content.length && content[position] >= '0' && content[position] <= '9') {
      offset = offset * 10 + (content[position] - '0');
      if (++digits > 12) {
        return true;
      }
      position++;
    }
    if (digits == 0 || !pointsToReferences(content, offset, keyword)) {
      return true;
    }
    position = skipWhitespace(content, position);
    if (!startsWith(content, position, EOF)) {
      return true;
    }
    return skipWhitespace(content, position + EOF.length) < content.length;
  }

  /** El desplazamiento apunta, antes de {@code startxref}, a {@code xref} o a {@code N G obj}. */
  private static boolean pointsToReferences(byte[] content, long offset, int keyword) {
    if (offset >= keyword) {
      return false;
    }
    int at = (int) offset;
    if (startsWith(content, at, XREF)) {
      return true;
    }
    int position = skipDigits(content, at);
    if (position == at) {
      return false;
    }
    int afterSpace = skipWhitespace(content, position);
    int generation = skipDigits(content, afterSpace);
    if (afterSpace == position || generation == afterSpace) {
      return false;
    }
    return startsWith(
        content, skipWhitespace(content, generation), "obj".getBytes(StandardCharsets.US_ASCII));
  }

  private static int skipDigits(byte[] content, int from) {
    int position = from;
    while (position < content.length && content[position] >= '0' && content[position] <= '9') {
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

  private static int lastIndexOf(byte[] content, byte[] value) {
    for (int start = content.length - value.length; start >= 0; start--) {
      if (startsWith(content, start, value)) {
        return start;
      }
    }
    return -1;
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
}
