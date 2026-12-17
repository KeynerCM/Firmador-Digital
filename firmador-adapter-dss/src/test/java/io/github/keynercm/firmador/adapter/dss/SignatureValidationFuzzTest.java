package io.github.keynercm.firmador.adapter.dss;

import com.code_intelligence.jazzer.junit.FuzzTest;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;

/**
 * Fuzzing (Jazzer) de la validación de firmas: diccionarios de firma, CMS, certificados, sellos de
 * tiempo y datos de revocación que trae un PDF ajeno.
 *
 * <p>Contrato: con cualquier contenido que el dominio acepte como PDF, la validación devuelve un
 * informe o falla con {@link SigningException}. Usa la PKI de prueba, sin red.
 *
 * <p>Semillas en {@code SignatureValidationFuzzTestInputs}: un PDF sin firma, otros firmados en B-B
 * y B-LTA con la PKI de prueba y tres ataques del corpus de pdf-insecurity.org ({@link PdfAttacks}:
 * guardado incremental, envoltura de la firma y anotación), que llevan al fuzzer al análisis de
 * modificaciones de DSS.
 */
class SignatureValidationFuzzTest {

  private static final DssSignatureValidator VALIDATOR =
      new DssSignatureValidator(TestPki.create().trustServices());

  @FuzzTest(maxDuration = "5m")
  void validate(byte[] data) {
    PdfDocument document;
    try {
      document = PdfDocument.of("fuzz.pdf", data);
    } catch (IllegalArgumentException rejected) {
      return;
    }
    try {
      VALIDATOR.validate(document);
    } catch (SigningException expected) {
      // Documento que no se puede validar: se informa con un mensaje.
    }
  }
}
