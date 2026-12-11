package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FirmadorCliTest {

  @TempDir Path dir;

  private final StringWriter out = new StringWriter();
  private final StringWriter err = new StringWriter();

  private int run(String... args) {
    return FirmadorCli.run(args, new PrintWriter(out, true), new PrintWriter(err, true));
  }

  @Test
  void helpListsTheCommands() {
    assertThat(run("--help")).isZero();
    assertThat(out.toString()).contains("certificados", "firmar", "validar", "ampliar", "lote");
  }

  @Test
  void validationOfAnUnsignedDocumentCanBeExportedAsJson() throws IOException {
    Path pdf = Files.write(dir.resolve("sin-firmas.pdf"), TestDocuments.blankPdf("x").content());
    Path report = dir.resolve("informe.json");

    int code = run("validar", pdf.toString(), "--informe", report.toString());

    assertThat(code).isEqualTo(1);
    assertThat(out.toString()).contains("El documento no tiene firmas.", "Informe guardado");
    assertThat(Files.readString(report)).contains("\"formato\" : \"firmador-informe-validacion\"");
    assertThat(run("validar", pdf.toString(), "--informe", report.toString())).isEqualTo(1);
    assertThat(err.toString()).contains("ya existe");
  }

  @Test
  void reportsMustBePdfOrJson() throws IOException {
    Path pdf = Files.write(dir.resolve("a.pdf"), TestDocuments.blankPdf("x").content());

    assertThat(run("validar", pdf.toString(), "--informe", dir.resolve("a.txt").toString()))
        .isEqualTo(1);
    assertThat(err.toString()).contains("debe terminar en .pdf o .json");
  }

  @Test
  void extendingAnUnsignedDocumentExplainsWhy() throws IOException {
    Path pdf = Files.write(dir.resolve("b.pdf"), TestDocuments.blankPdf("x").content());

    assertThat(run("ampliar", pdf.toString())).isEqualTo(1);
    assertThat(err.toString()).contains("no tiene firmas que ampliar");
    assertThat(dir.resolve("b-lta.pdf")).doesNotExist();
  }

  @Test
  void batchNeedsSomePdf() throws IOException {
    Path empty = Files.createDirectory(dir.resolve("vacia"));

    assertThat(run("lote", empty.toString())).isEqualTo(1);
    assertThat(err.toString()).contains("No se encontraron documentos PDF");
  }

  @Test
  void batchRejectsAnUnknownPage() throws IOException {
    Path pdf = Files.write(dir.resolve("c.pdf"), TestDocuments.blankPdf("x").content());

    assertThat(run("lote", pdf.toString(), "--pagina", "final")).isEqualTo(1);
    assertThat(err.toString()).contains("--pagina debe ser un número o 'ultima'");
  }

  @Test
  void versionIsReported() {
    assertThat(run("--version")).isZero();
    assertThat(out.toString()).startsWith("Firmador Digital ");
  }

  @Test
  void unknownOptionsAreUsageErrors() {
    assertThat(run("firmar", "--opcion-inexistente", "a.pdf")).isEqualTo(2);
  }

  @Test
  void slotRequiresPkcs11() {
    assertThat(run("certificados", "--slot", "3")).isEqualTo(1);
    assertThat(err.toString()).contains("--slot solo aplica junto con --pkcs11");
  }

  @Test
  void errorsAreShownWithoutStackTraces() {
    int code = run("validar", dir.resolve("no-existe.pdf").toString());

    assertThat(code).isEqualTo(1);
    assertThat(err.toString()).startsWith("Error: ").doesNotContain("\tat ");
  }

  @Test
  void rejectsFilesThatAreNotPdf() throws IOException {
    Path text = Files.writeString(dir.resolve("nota.pdf"), "no soy un PDF");

    assertThat(run("validar", text.toString())).isEqualTo(1);
    assertThat(err.toString()).contains("no es un documento PDF");
  }

  @Test
  void signingWarnsAboutActiveContent() {
    StringWriter text = new StringWriter();
    PrintWriter writer = new PrintWriter(text, true);

    SignCommand.warnAboutActiveContent(writer, java.util.Set.of());
    assertThat(text.toString()).isEmpty();

    SignCommand.warnAboutActiveContent(
        writer,
        java.util.EnumSet.of(
            io.github.keynercm.firmador.domain.ActiveContent.JAVASCRIPT,
            io.github.keynercm.firmador.domain.ActiveContent.EMBEDDED_FILES));
    assertThat(text.toString())
        .contains("Advertencia: este PDF tiene contenido activo")
        .contains("JavaScript")
        .contains("Archivos adjuntos")
        .contains("Firme solo si confía en el origen");
  }
}
