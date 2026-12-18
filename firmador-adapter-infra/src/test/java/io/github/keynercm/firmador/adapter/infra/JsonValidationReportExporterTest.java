package io.github.keynercm.firmador.adapter.infra;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class JsonValidationReportExporterTest {

  private static final Instant SIGNED = Instant.parse("2026-12-10T20:15:30Z");

  @Test
  void writesTheDocumentAndEachSignature() {
    SignatureDetails details =
        new SignatureDetails(
            List.of(
                new CertificateInfo(
                    "MARÍA PÉREZ",
                    Optional.of("CPF-01-0000-0000"),
                    "CA SINPE - PERSONA FISICA v2",
                    "0a1b",
                    SIGNED.minusSeconds(100),
                    SIGNED.plusSeconds(100))),
            true,
            true,
            true,
            new RevocationInfo(
                RevocationInfo.Status.GOOD,
                Optional.of("OCSP"),
                Optional.of(SIGNED),
                Optional.empty()),
            List.of(new TimestampInfo(TimestampInfo.Kind.SIGNATURE, SIGNED, "TSA SINPE", true)),
            Set.of(LaterChange.OTHER_SIGNATURES),
            List.of(),
            List.of("aviso"));
    SignatureCheck check =
        new SignatureCheck(
            "S-1",
            "MARÍA PÉREZ",
            Indication.TOTAL_PASSED,
            Optional.empty(),
            Optional.of(SignatureLevel.B_LTA),
            Optional.of(SIGNED),
            Optional.of(details));
    DocumentValidation validation =
        new DocumentValidation(
            "contrato.pdf", "ab".repeat(32), 10, SIGNED, new ValidationReport(List.of(check)));
    JsonValidationReportExporter exporter = new JsonValidationReportExporter("Firmador 0.5.0");

    JsonNode root = JsonMapper.builder().build().readTree(exporter.export(validation));

    assertThat(exporter.format()).isEqualTo(ReportFormat.JSON);
    assertThat(root.get("formato").asString()).isEqualTo("firmador-informe-validacion");
    assertThat(root.get("version").asInt()).isEqualTo(1);
    assertThat(root.get("validadoEl").asString()).isEqualTo("2026-12-10T20:15:30Z");
    assertThat(root.get("documento").get("sha256").asString()).isEqualTo("ab".repeat(32));
    assertThat(root.get("todasValidasLargoPlazo").asBoolean()).isTrue();
    JsonNode signature = root.get("firmas").get(0);
    assertThat(signature.get("veredicto").asString()).isEqualTo("VALID_LONG_TERM");
    assertThat(signature.get("nivel").asString()).isEqualTo("PAdES-BASELINE-LTA");
    assertThat(signature.get("horaCertificada").asString()).isEqualTo("2026-12-10T20:15:30Z");
    assertThat(signature.get("cadena").get(0).get("identificacion").asString())
        .isEqualTo("CPF-01-0000-0000");
    assertThat(signature.get("revocacion").get("estado").asString()).isEqualTo("GOOD");
    assertThat(signature.get("sellosDeTiempo").get(0).get("autoridad").asString())
        .isEqualTo("TSA SINPE");
    assertThat(signature.get("cambiosPosteriores").get(0).asString()).isEqualTo("OTHER_SIGNATURES");
    assertThat(signature.get("advertencias").get(0).asString()).isEqualTo("aviso");
    assertThat(signature.has("subindicacion")).isFalse();
  }

  @Test
  void signaturesWithoutDetailOnlyHaveTheSummary() {
    SignatureCheck check =
        new SignatureCheck(
            "S-1",
            "X",
            Indication.INDETERMINATE,
            Optional.of("NO_POE"),
            Optional.empty(),
            Optional.empty());
    DocumentValidation validation =
        new DocumentValidation(
            "a.pdf", "00".repeat(32), 1, SIGNED, new ValidationReport(List.of(check)));

    JsonNode signature =
        JsonMapper.builder()
            .build()
            .readTree(new JsonValidationReportExporter("x").export(validation))
            .get("firmas")
            .get(0);

    assertThat(signature.get("subindicacion").asString()).isEqualTo("NO_POE");
    assertThat(signature.has("cadena")).isFalse();
    assertThat(signature.get("validaLargoPlazo").asBoolean()).isFalse();
  }
}
