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

    assertThat(temporaryFiles()).isEqualTo(before);
  }
}
