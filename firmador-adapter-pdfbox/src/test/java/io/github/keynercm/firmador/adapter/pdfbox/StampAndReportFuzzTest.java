package io.github.keynercm.firmador.adapter.pdfbox;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fuzzing (Jazzer) del sello y del informe de validación, que dibujan datos ajenos: la imagen que
 * elige el usuario (o trae una plantilla importada) y los nombres de certificados y TSA de los
 * documentos que se validan (auditoría v1 §4.4).
 *
 * <p>Contrato: cada operación termina normalmente o con {@link SigningException} o, si el dominio
 * rechaza el dato, {@link IllegalArgumentException}. Cualquier otra excepción, un cuelgue o un
 * consumo desmedido de memoria es un hallazgo.
 */
class StampAndReportFuzzTest {

  private static final Java2dStampRenderer RENDERER = new Java2dStampRenderer();
  private static final PdfValidationReportExporter EXPORTER =
      new PdfValidationReportExporter(ZoneOffset.UTC, "Firmador Digital (fuzzing)");
  private static final Instant SIGNED = Instant.parse("2026-12-10T14:05:00Z");

  @FuzzTest(maxDuration = "5m")
  void stampImage(byte[] data) {
    StampElement.Image image;
    try {
      image = new StampElement.Image(new StampBox(0, 0, 100, 50), data);
    } catch (IllegalArgumentException rejected) {
      return;
    }
    StampTemplate template = new StampTemplate("Fuzz", 120, 60, List.of(image));
    StampValues values =
        new StampValues(
            "PERSONA DE PRUEBA",
            Optional.empty(),
            ZonedDateTime.of(2026, 12, 10, 8, 5, 0, 0, ZoneOffset.UTC),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());
    try {
      RENDERER.render(
          new VisibleStamp(template, new StampPlacement(1, 0, 0, 120), Optional.empty()), values);
    } catch (SigningException expected) {
      // Imagen dañada, de otro formato o demasiado grande: se rechaza con un mensaje.
    }
  }

  @FuzzTest(maxDuration = "5m")
  void reportText(FuzzedDataProvider data) {
    String documentName = data.consumeString(5_000);
    String signer = data.consumeString(5_000);
    String holder = data.consumeString(2_000);
    String issuer = data.consumeString(2_000);
    String producer = data.consumeString(2_000);
    String message = data.consumeRemainingAsString();
    try {
      CertificateInfo certificate =
          new CertificateInfo(
              signer, Optional.of(holder), issuer, "01", SIGNED.minusSeconds(86_400), SIGNED);
      SignatureDetails details =
          new SignatureDetails(
              List.of(certificate),
              true,
              true,
              true,
              RevocationInfo.unknown(),
              List.of(new TimestampInfo(TimestampInfo.Kind.SIGNATURE, SIGNED, producer, false)),
              Set.of(),
              List.of(message),
              List.of(message));
      SignatureCheck check =
          new SignatureCheck(
              "id",
              signer,
              Indication.TOTAL_PASSED,
              Optional.empty(),
              Optional.of(SignatureLevel.B_LTA),
              Optional.of(SIGNED),
              Optional.of(details));
      EXPORTER.export(
          new DocumentValidation(
              documentName.isBlank() ? "fuzz.pdf" : documentName,
              "00".repeat(32),
              1,
              SIGNED,
              new ValidationReport(List.of(check))));
    } catch (IllegalArgumentException | SigningException expected) {
      // El dominio rechaza el dato, o el informe no se pudo generar y lo dice.
    }
  }
}
