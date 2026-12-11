package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.DssPadesExtender;
import io.github.keynercm.firmador.adapter.dss.DssPadesSigner;
import io.github.keynercm.firmador.adapter.dss.DssSignatureValidator;
import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.adapter.infra.JsonValidationReportExporter;
import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxPreview;
import io.github.keynercm.firmador.adapter.pdfbox.PdfValidationReportExporter;
import io.github.keynercm.firmador.application.BatchItemResult;
import io.github.keynercm.firmador.application.BatchSettings;
import io.github.keynercm.firmador.application.ExtendToLongTermUseCase;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RelativeStampPosition;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Fase 5 de punta a punta con los adaptadores reales y la PKI de prueba: lote con sello, ampliación
 * a LTA de una firma sin sello de tiempo e informe de validación exportado.
 */
class Phase5IntegrationTest {

  @TempDir Path dir;

  private final TestPki pki = TestPki.create();
  private final DssSignatureValidator validator = new DssSignatureValidator(pki.trustServices());
  private final ValidateDocumentUseCase validate =
      new ValidateDocumentUseCase(validator, Clock.systemUTC());

  @Test
  void signsABatchFromDiskWithTheStampOnTheLastPage() throws IOException {
    Path first = write("uno.pdf", TestDocuments.blankPdf("uno.pdf"));
    Path second = write("dos.pdf", TestDocuments.blankPdf("dos.pdf"));
    Path out = Files.createDirectory(dir.resolve("firmados"));
    SignBatchUseCase batch =
        new SignBatchUseCase(
            new SignDocumentUseCase(
                new DssPadesSigner(pki.trustServices()),
                validator,
                new Java2dStampRenderer(),
                Clock.systemUTC()),
            new PdfBoxPreview());
    BatchSettings settings =
        new BatchSettings(
            pki.signingKey(),
            Optional.of("Aprobación"),
            Optional.empty(),
            Optional.of(StampTemplateJson.defaultTemplate()),
            new RelativeStampPosition(1, true, 0.9, 0.9, 200),
            Optional.of("Coordinador"));

    List<BatchItemResult> results =
        batch.signAll(
            BatchCommand.expand(List.of(first, second)),
            new BatchCommand.DiskBatch(out),
            settings,
            pki.token(),
            (done, total, result) -> {},
            () -> false);

    assertThat(results).hasSize(2).allMatch(BatchItemResult::isSigned);
    for (String name : List.of("uno-firmado.pdf", "dos-firmado.pdf")) {
      PdfDocument signed = PdfDocument.of(name, Files.readAllBytes(out.resolve(name)));
      assertThat(validate.validate(signed).signatures())
          .singleElement()
          .satisfies(check -> assertThat(check.isValidLongTerm()).isTrue());
    }
    // Un segundo lote sobre la misma carpeta no reemplaza los firmados anteriores.
    batch.signAll(
        List.of(first),
        new BatchCommand.DiskBatch(out),
        settings,
        pki.token(),
        (d, t, r) -> {},
        () -> false);
    assertThat(out.resolve("uno-firmado (2).pdf")).exists();
  }

  @Test
  void extendsASignatureWithoutTimestampAndExportsTheReport() throws IOException {
    PdfDocument basic =
        new DssPadesSigner(pki.trustServices())
            .sign(
                SignatureRequest.of(TestDocuments.blankPdf("adobe.pdf"), pki.signingKey()),
                Optional.empty(),
                pki.token(),
                SignatureLevel.B_B);
    assertThat(validate.validate(basic).signatures().getFirst().verdict())
        .isNotEqualTo(SignatureCheck.Verdict.VALID_LONG_TERM);

    PdfDocument extended =
        new ExtendToLongTermUseCase(new DssPadesExtender(pki.trustServices()), validator)
            .extend(basic);
    DocumentValidation validation = validate.validateInDetail(extended);

    assertThat(validation.allValidLongTerm()).isTrue();
    byte[] pdf =
        new PdfValidationReportExporter(ZoneId.of("America/Costa_Rica"), "Firmador prueba")
            .export(validation);
    assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    String json =
        new String(
            new JsonValidationReportExporter("Firmador prueba").export(validation),
            StandardCharsets.UTF_8);
    assertThat(json).contains("\"veredicto\" : \"VALID_LONG_TERM\"", "\"revocacion\"");

    StringWriter console = new StringWriter();
    ValidateCommand.print(new PrintWriter(console, true), validation, ZoneId.of("UTC"));
    assertThat(console.toString())
        .contains("veredicto: Firma válida a largo plazo")
        .contains("hora certificada: ")
        .contains("cadena de confianza: sí")
        .contains("revocación: Vigente, no revocado (CRL)")
        .contains("sello de tiempo de documento: ");
  }

  private Path write(String name, PdfDocument document) throws IOException {
    return Files.write(dir.resolve(name), document.content());
  }
}
