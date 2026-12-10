package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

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
  void helpListsTheThreeCommands() {
    assertThat(run("--help")).isZero();
    assertThat(out.toString()).contains("certificados", "firmar", "validar");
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
}
