package io.github.keynercm.firmador.adapter.pdfbox;

import com.code_intelligence.jazzer.junit.FuzzTest;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;

/**
 * Fuzzing (Jazzer) de la lectura de PDF con PDFBox: lo primero que toca un documento que el usuario
 * abre, venga de donde venga.
 *
 * <p>Contrato: con cualquier contenido que el dominio acepte como PDF, cada operación termina
 * normalmente o con {@link SigningException}, que la interfaz sabe explicar. Cualquier otra
 * excepción, un cuelgue o un consumo desmedido de memoria es un hallazgo.
 *
 * <p>En {@code ./gradlew test} corre solo las semillas de {@code PdfParsingFuzzTestInputs}; con
 * {@code JAZZER_FUZZ=1} genera entradas nuevas (ver docs/fuzzing.md).
 */
class PdfParsingFuzzTest {

  private static final PdfBoxPreview PREVIEW = new PdfBoxPreview();
  private static final PdfBoxContentInspector INSPECTOR = new PdfBoxContentInspector();

  @FuzzTest(maxDuration = "5m")
  void pageSizes(byte[] data) {
    PdfDocument document = document(data);
    if (document == null) {
      return;
    }
    try {
      PREVIEW.pageSizes(document);
    } catch (SigningException expected) {
      // Documento dañado o protegido: se rechaza con un mensaje.
    }
  }

  @FuzzTest(maxDuration = "5m")
  void activeContent(byte[] data) {
    PdfDocument document = document(data);
    if (document == null) {
      return;
    }
    try {
      INSPECTOR.inspect(document);
    } catch (SigningException expected) {
      // Documento dañado o protegido: se rechaza con un mensaje.
    }
  }

  @FuzzTest(maxDuration = "5m")
  void renderFirstPage(byte[] data) {
    PdfDocument document = document(data);
    if (document == null) {
      return;
    }
    try {
      PREVIEW.renderPage(document, 1, 0.25);
    } catch (SigningException expected) {
      // Documento dañado, sin páginas o protegido: se rechaza con un mensaje.
    }
  }

  /** El documento, o {@code null} si el dominio ya lo rechaza (no empieza como un PDF). */
  static PdfDocument document(byte[] data) {
    try {
      return PdfDocument.of("fuzz.pdf", data);
    } catch (IllegalArgumentException rejected) {
      return null;
    }
  }
}
