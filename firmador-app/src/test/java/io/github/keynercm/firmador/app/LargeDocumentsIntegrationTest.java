package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.DssPadesSigner;
import io.github.keynercm.firmador.adapter.dss.DssSignatureValidator;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxContentInspector;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxPreview;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Caso crítico 5 del plan de QA: un documento de 500 páginas y otro cerca del máximo de 100 MiB
 * recorren el flujo completo con los adaptadores reales, en el heap de 1 GiB de las pruebas (el de
 * un equipo de 4 GB): vista previa, revisión de contenido activo, firma LTA con autoverificación,
 * validación y cofirma. Las mediciones están en {@code docs/documentos-grandes.md}.
 */
class LargeDocumentsIntegrationTest {

  private static final TestPki FIRST_SIGNER = TestPki.create();
  private static final TestPki SECOND_SIGNER = TestPki.create();

  /**
   * El tope protege contra volver a comparar a ojo las 500 páginas al cofirmar (30 s cada vez). En
   * los ejecutores de Windows de la CI el flujo completo llegó a pasar de 2 minutos sin regresión,
   * así que el tope es de 4.
   */
  @Test
  @Timeout(value = 4, unit = TimeUnit.MINUTES)
  void aDocumentOf500PagesGoesThroughTheWholeFlow() {
    goesThroughTheWholeFlow(LargeDocuments.textPages(500), 500);
  }

  @Test
  @Timeout(value = 4, unit = TimeUnit.MINUTES)
  void aScannedDocumentNearTheMaximumSizeGoesThroughTheWholeFlow() {
    PdfDocument scanned = LargeDocuments.scannedPages(33, 1000);
    assertThat(scanned.size())
        .isGreaterThan(90 * 1024 * 1024)
        .isLessThan(PdfDocument.MAX_SIZE_BYTES);

    goesThroughTheWholeFlow(scanned, 33);
  }

  private static void goesThroughTheWholeFlow(PdfDocument document, int pages) {
    PdfBoxPreview preview = new PdfBoxPreview();
    assertThat(preview.pageSizes(document)).hasSize(pages);
    PageImage last = preview.renderPage(document, pages, 1.0);
    assertThat(last.widthPixels()).isPositive();
    assertThat(new PdfBoxContentInspector().inspect(document)).isEmpty();

    PdfDocument once =
        useCase(FIRST_SIGNER)
            .sign(SignatureRequest.of(document, FIRST_SIGNER.signingKey()), FIRST_SIGNER.token());
    assertThat(validate(once).signatures())
        .singleElement()
        .satisfies(check -> assertThat(check.isValidLongTerm()).isTrue());

    // La autoverificación de la cofirma exige que la firma nueva quede LTA válida.
    PdfDocument twice =
        useCase(SECOND_SIGNER)
            .sign(SignatureRequest.of(once, SECOND_SIGNER.signingKey()), SECOND_SIGNER.token());
    ValidationReport report = validate(twice);

    assertThat(report.signatures()).hasSize(2);
    SignatureCheck first =
        report.signatures().stream()
            .filter(check -> validate(once).signatureIds().contains(check.id()))
            .findFirst()
            .orElseThrow();
    assertThat(first.isValidLongTerm()).isTrue();
    assertThat(first.details().orElseThrow().laterChanges())
        .containsExactly(LaterChange.OTHER_SIGNATURES);
  }

  private static ValidationReport validate(PdfDocument document) {
    return new DssSignatureValidator(FIRST_SIGNER.trustServices()).validate(document);
  }

  private static SignDocumentUseCase useCase(TestPki pki) {
    return new SignDocumentUseCase(
        new DssPadesSigner(pki.trustServices()),
        new DssSignatureValidator(pki.trustServices()),
        new Java2dStampRenderer(),
        Clock.systemUTC());
  }
}
