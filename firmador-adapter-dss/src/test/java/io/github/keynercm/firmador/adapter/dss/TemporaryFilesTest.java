package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Los archivos temporales de DSS contienen el documento del usuario: no deben quedar después de
 * firmar, ampliar o validar.
 */
class TemporaryFilesTest {

  private static Set<Path> temporaryFiles() throws IOException {
    try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
      return files
          .filter(file ->
              String.valueOf(file.getFileName()).startsWith(PdfObjFactories.TEMP_FILE_PREFIX))
          .collect(Collectors.toSet());
    }
  }

  @Test
  void signingExtendingAndValidatingLeaveNoTemporaryFilesBehind() throws IOException {
    TestPki pki = TestPki.create();
    Set<Path> before = temporaryFiles();

    PdfDocument basic =
        new DssPadesSigner(pki.trustServices())
            .sign(
                SignatureRequest.of(TestDocuments.blankPdf("temporal.pdf"), pki.signingKey()),
                Optional.empty(),
                pki.token(),
                SignatureLevel.B_T);
    PdfDocument extended =
        new DssPadesExtender(pki.trustServices()).extend(basic, SignatureLevel.B_LTA);
    new DssSignatureValidator(pki.trustServices()).validate(extended);

    assertThat(leftAfterWaiting(before)).isEmpty();
  }

  /**
   * Archivos nuevos que siguen ahí después de esperar hasta 10 segundos. En Windows el antivirus
   * puede retener un archivo recién cerrado y demorar su borrado; una fuga real no desaparece.
   */
  private static Set<Path> leftAfterWaiting(Set<Path> before) throws IOException {
    Set<Path> left = Set.of();
    for (int attempt = 0; attempt < 20; attempt++) {
      left =
          temporaryFiles().stream()
              .filter(file -> !before.contains(file))
              .collect(Collectors.toSet());
      if (left.isEmpty()) {
        return left;
      }
      try {
        Thread.sleep(500);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return left;
      }
    }
    return left;
  }
}
