package io.github.keynercm.firmador.adapter.dss.testing;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Documentos PDF mínimos y válidos para pruebas, sin depender de una librería de PDF. */
public final class TestDocuments {

  private static final String[] OBJECTS = {
    "<< /Type /Catalog /Pages 2 0 R >>",
    "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << >> >>"
  };

  private TestDocuments() {}

  /**
   * PDF de una página en blanco, con la tabla de referencias cruzadas calculada.
   *
   * @param name nombre del documento
   * @return el documento
   */
  public static PdfDocument blankPdf(String name) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    write(out, "%PDF-1.7\n%\u00e2\u00e3\u00cf\u00d3\n");
    List<Integer> offsets = new ArrayList<>();
    for (int index = 0; index < OBJECTS.length; index++) {
      offsets.add(out.size());
      write(out, (index + 1) + " 0 obj\n" + OBJECTS[index] + "\nendobj\n");
    }
    int xref = out.size();
    StringBuilder table = new StringBuilder("xref\n0 " + (OBJECTS.length + 1) + "\n");
    table.append("0000000000 65535 f \n");
    // Cada entrada de la tabla xref ocupa exactamente 20 bytes, con fin de línea " \n".
    offsets.forEach(
        offset -> table.append(String.format(Locale.ROOT, "%010d", offset)).append(" 00000 n \n"));
    table
        .append("trailer\n<< /Size ")
        .append(OBJECTS.length + 1)
        .append(" /Root 1 0 R >>\nstartxref\n")
        .append(xref)
        .append("\n%%EOF\n");
    write(out, table.toString());
    return PdfDocument.of(name, out.toByteArray());
  }

  private static void write(ByteArrayOutputStream out, String text) {
    out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
  }
}
