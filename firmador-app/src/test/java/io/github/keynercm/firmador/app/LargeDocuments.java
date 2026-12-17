package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PDF grandes para las pruebas de volumen (caso crítico 5 del plan de QA), escritos byte a byte con
 * su tabla de referencias, sin depender de una librería de PDF.
 */
final class LargeDocuments {

  private LargeDocuments() {}

  /**
   * Documento de texto, como un expediente o un reglamento largo.
   *
   * @param pages cantidad de páginas
   * @return el documento
   */
  static PdfDocument textPages(int pages) {
    Builder pdf = new Builder();
    for (int page = 1; page <= pages; page++) {
      StringBuilder content = new StringBuilder("BT /F1 11 Tf 72 740 Td 14 TL\n");
      content.append("(Pagina ").append(page).append(" de ").append(pages).append(") Tj T*\n");
      for (int line = 0; line < 40; line++) {
        content
            .append("(Linea ")
            .append(line + 1)
            .append(" del documento de prueba de volumen.) '\n");
      }
      content.append("ET\n");
      pdf.page(content.toString(), null);
    }
    return pdf.build("expediente-" + pages + "-paginas.pdf");
  }

  /**
   * Documento escaneado: cada página es una imagen sin comprimir de datos aleatorios, que no se
   * pueden comprimir, para que el archivo pese lo que se pide.
   *
   * @param pages cantidad de páginas
   * @param side lado de cada imagen en píxeles (RGB, 3 bytes por píxel)
   * @return el documento
   */
  static PdfDocument scannedPages(int pages, int side) {
    Noise noise = new Noise(20261214L);
    Builder pdf = new Builder();
    for (int page = 1; page <= pages; page++) {
      byte[] pixels = new byte[side * side * 3];
      noise.fill(pixels);
      pdf.page("q 540 0 0 720 36 36 cm /Im1 Do Q\n", new Image(side, pixels));
    }
    return pdf.build("escaneado-" + pages + "-paginas.pdf");
  }

  /**
   * Ruido determinista (xorshift64) para las imágenes: se repite igual en cada ejecución y no se
   * puede comprimir. No es para nada criptográfico.
   */
  private static final class Noise {
    private long state;

    Noise(long seed) {
      this.state = seed;
    }

    void fill(byte[] bytes) {
      for (int i = 0; i < bytes.length; i++) {
        state ^= state << 13;
        state ^= state >>> 7;
        state ^= state << 17;
        bytes[i] = (byte) state;
      }
    }
  }

  /** Imagen RGB cuadrada; los píxeles no se copian, solo se escriben una vez en el archivo. */
  private static final class Image {
    private final int side;
    private final byte[] pixels;

    Image(int side, byte[] pixels) {
      this.side = side;
      this.pixels = pixels;
    }

    int side() {
      return side;
    }

    byte[] pixels() {
      return pixels;
    }
  }

  /** Arma el archivo: catálogo, árbol de páginas, fuente y, por página, contenido e imagen. */
  private static final class Builder {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final List<Integer> offsets = new ArrayList<>();
    private final List<Integer> pageObjects = new ArrayList<>();
    private final List<Runnable> pending = new ArrayList<>();

    /** Objetos 1 (catálogo), 2 (páginas) y 3 (fuente) se escriben al final, con las páginas. */
    private int next = 4;

    void page(String content, Image image) {
      int pageNumber = next++;
      int contentNumber = next++;
      int imageNumber = image == null ? 0 : next++;
      pageObjects.add(pageNumber);
      String resources =
          image == null
              ? "<< /Font << /F1 3 0 R >> >>"
              : "<< /Font << /F1 3 0 R >> /XObject << /Im1 " + imageNumber + " 0 R >> >>";
      pending.add(() -> {
        object(
            pageNumber,
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources "
                + resources
                + " /Contents "
                + contentNumber
                + " 0 R >>");
        stream(contentNumber, "", content.getBytes(StandardCharsets.ISO_8859_1));
        if (image != null) {
          stream(
              imageNumber,
              "/Type /XObject /Subtype /Image /Width "
                  + image.side()
                  + " /Height "
                  + image.side()
                  + " /ColorSpace /DeviceRGB /BitsPerComponent 8 ",
              image.pixels());
        }
      });
    }

    PdfDocument build(String name) {
      write("%PDF-1.7\n%âãÏÓ\n");
      for (int i = 0; i < next; i++) {
        offsets.add(0);
      }
      object(1, "<< /Type /Catalog /Pages 2 0 R >>");
      StringBuilder kids = new StringBuilder();
      pageObjects.forEach(number -> kids.append(number).append(" 0 R "));
      object(2, "<< /Type /Pages /Kids [" + kids + "] /Count " + pageObjects.size() + " >>");
      object(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
      pending.forEach(Runnable::run);
      int xref = out.size();
      StringBuilder table = new StringBuilder("xref\n0 " + next + "\n0000000000 65535 f \n");
      for (int number = 1; number < next; number++) {
        // Cada entrada ocupa exactamente 20 bytes y termina en " \n" en cualquier sistema.
        table
            .append(String.format(Locale.ROOT, "%010d", offsets.get(number)))
            .append(" 00000 n \n");
      }
      table
          .append("trailer\n<< /Size ")
          .append(next)
          .append(" /Root 1 0 R >>\nstartxref\n")
          .append(xref)
          .append("\n%%EOF\n");
      write(table.toString());
      return PdfDocument.of(name, out.toByteArray());
    }

    private void object(int number, String body) {
      offsets.set(number, out.size());
      write(number + " 0 obj\n" + body + "\nendobj\n");
    }

    private void stream(int number, String dictionary, byte[] data) {
      offsets.set(number, out.size());
      write(number + " 0 obj\n<< " + dictionary + "/Length " + data.length + " >>\nstream\n");
      out.writeBytes(data);
      write("\nendstream\nendobj\n");
    }

    private void write(String text) {
      out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }
  }
}
