package io.github.keynercm.firmador.adapter.dss;

import java.nio.charset.StandardCharsets;

/**
 * Detecta datos después del último {@code %%EOF} de un PDF que no forman una revisión.
 *
 * <p>Un guardado incremental malicioso puede agregar objetos al final sin tabla de referencias ni
 * {@code startxref} (<em>incremental saving attack</em>, pdf-insecurity.org). DSS y PDFBox siguen
 * el último {@code startxref} y no los ven, así que la firma sale intacta; un lector que
 * reconstruye el archivo sí podría mostrarlos.
 */
final class TrailingData {

  private static final byte[] EOF = "%%EOF".getBytes(StandardCharsets.US_ASCII);

  private TrailingData() {}

  /**
   * Indica si hay algo más que espacios en blanco después del último {@code %%EOF}.
   *
   * @param content bytes del PDF
   * @return {@code true} si el archivo sigue con datos después de su final
   */
  static boolean present(byte[] content) {
    int end = lastIndexOfEof(content);
    if (end < 0) {
      return false;
    }
    for (int i = end + EOF.length; i < content.length; i++) {
      if (!isWhitespace(content[i])) {
        return true;
      }
    }
    return false;
  }

  private static int lastIndexOfEof(byte[] content) {
    outer:
    for (int start = content.length - EOF.length; start >= 0; start--) {
      for (int j = 0; j < EOF.length; j++) {
        if (content[start + j] != EOF[j]) {
          continue outer;
        }
      }
      return start;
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
