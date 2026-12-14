package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SignatureDetailsTest {

  private static final Instant T1 = Instant.parse("2026-12-01T15:00:00Z");
  private static final Instant T2 = Instant.parse("2026-12-01T15:00:05Z");

  private static CertificateInfo certificate() {
    return new CertificateInfo(
        "PERSONA DE PRUEBA",
        Optional.of("CPF-01-0000-0000"),
        "CA SINPE - PERSONA FISICA v2",
        "0a1b",
        T1.minusSeconds(86_400),
        T1.plusSeconds(86_400));
  }

  private static SignatureDetails details(
      List<TimestampInfo> timestamps, Set<LaterChange> changes) {
    return new SignatureDetails(
        List.of(certificate()),
        true,
        true,
        true,
        RevocationInfo.unknown(),
        timestamps,
        changes,
        List.of(),
        List.of());
  }

  @Test
  void certifiedTimeIsTheEarliestValidTimestamp() {
    SignatureDetails details =
        details(
            List.of(
                new TimestampInfo(TimestampInfo.Kind.DOCUMENT, T2, "TSA", true),
                new TimestampInfo(TimestampInfo.Kind.SIGNATURE, T1.minusSeconds(1), "TSA", false),
                new TimestampInfo(TimestampInfo.Kind.SIGNATURE, T1, "TSA", true)),
            Set.of());

    assertThat(details.certifiedTime()).contains(T1);
    assertThat(details.timestamps())
        .extracting(TimestampInfo::productionTime)
        .containsExactly(T1.minusSeconds(1), T1, T2);
  }

  @Test
  void withoutValidTimestampsThereIsNoCertifiedTime() {
    assertThat(details(List.of(), Set.of()).certifiedTime()).isEmpty();
  }

  @Test
  void onlyOtherSignaturesAndFormFillAreNotSuspicious() {
    assertThat(
            details(List.of(), EnumSet.of(LaterChange.OTHER_SIGNATURES, LaterChange.FORM_FILL))
                .hasSuspiciousChanges())
        .isFalse();
    assertThat(details(List.of(), EnumSet.of(LaterChange.ANNOTATIONS)).hasSuspiciousChanges())
        .isTrue();
    assertThat(details(List.of(), EnumSet.of(LaterChange.UNDEFINED)).hasSuspiciousChanges())
        .isTrue();
    assertThat(details(List.of(), EnumSet.of(LaterChange.VISUAL_DIFFERENCE)).hasSuspiciousChanges())
        .isTrue();
    assertThat(details(List.of(), EnumSet.of(LaterChange.TRAILING_DATA)).hasSuspiciousChanges())
        .isTrue();
  }

  @Test
  void copiesCollectionsAndKeepsEnumOrder() {
    List<String> errors = new ArrayList<>();
    SignatureDetails details =
        new SignatureDetails(
            List.of(certificate()),
            true,
            true,
            true,
            RevocationInfo.unknown(),
            List.of(),
            Set.of(LaterChange.VISUAL_DIFFERENCE, LaterChange.OTHER_SIGNATURES),
            errors,
            List.of());
    errors.add("tarde");

    assertThat(details.errors()).isEmpty();
    assertThat(details.laterChanges())
        .containsExactly(LaterChange.OTHER_SIGNATURES, LaterChange.VISUAL_DIFFERENCE);
    assertThat(details.signer()).contains(certificate());
  }

  @Test
  void certificateValidityIncludesBothEnds() {
    CertificateInfo certificate = certificate();

    assertThat(certificate.isValidAt(certificate.notBefore())).isTrue();
    assertThat(certificate.isValidAt(certificate.notAfter())).isTrue();
    assertThat(certificate.isValidAt(certificate.notAfter().plusSeconds(1))).isFalse();
  }

  @Test
  void verdictCombinesIndicationAndLevel() {
    assertThat(check(Indication.TOTAL_PASSED, SignatureLevel.B_LTA).verdict())
        .isEqualTo(SignatureCheck.Verdict.VALID_LONG_TERM);
    assertThat(check(Indication.TOTAL_PASSED, SignatureLevel.B_B).verdict())
        .isEqualTo(SignatureCheck.Verdict.VALID_SHORT_TERM);
    assertThat(check(Indication.INDETERMINATE, SignatureLevel.B_LTA).verdict())
        .isEqualTo(SignatureCheck.Verdict.INDETERMINATE);
    assertThat(check(Indication.TOTAL_FAILED, SignatureLevel.B_LTA).verdict())
        .isEqualTo(SignatureCheck.Verdict.INVALID);
    assertThat(SignatureCheck.Verdict.VALID_SHORT_TERM.description())
        .contains("sin garantía de validez en el tiempo");
  }

  @Test
  void documentValidationIdentifiesTheDocument() {
    PdfDocument document =
        PdfDocument.of("a.pdf", "%PDF-1.7 hola".getBytes(StandardCharsets.UTF_8));
    ValidationReport report =
        new ValidationReport(List.of(check(Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));

    DocumentValidation validation = DocumentValidation.of(document, T1, report);

    assertThat(validation.documentName()).isEqualTo("a.pdf");
    assertThat(validation.sha256()).hasSize(64).isEqualTo(document.sha256());
    assertThat(validation.size()).isEqualTo(document.size());
    assertThat(validation.allValidLongTerm()).isTrue();
    assertThat(
            DocumentValidation.of(document, T1, new ValidationReport(List.of())).allValidLongTerm())
        .isFalse();
    assertThatThrownBy(() -> new DocumentValidation("a", "b", -1, T1, report))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void sha256MatchesAKnownValue() {
    PdfDocument document = PdfDocument.of("a.pdf", "%PDF-".getBytes(StandardCharsets.US_ASCII));

    assertThat(document.sha256())
        .isEqualTo("38523c087796e5d5dd1cf9bad1fb026781a838dd9dd2cf8af58b9f6502a46778");
  }

  private static SignatureCheck check(Indication indication, SignatureLevel level) {
    return new SignatureCheck(
        "id", "X", indication, Optional.empty(), Optional.of(level), Optional.empty());
  }
}
