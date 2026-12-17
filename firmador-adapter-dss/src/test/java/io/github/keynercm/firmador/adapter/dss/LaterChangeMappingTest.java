package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import eu.europa.esig.dss.diagnostic.jaxb.XmlObjectModification;
import eu.europa.esig.dss.enumerations.PdfObjectModificationType;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Cómo se separan las firmas nuevas de los campos llenados, y cuándo se compara todo a ojo. */
class LaterChangeMappingTest {

  private static XmlObjectModification modification(
      PdfObjectModificationType action, String fieldName) {
    XmlObjectModification modification = new XmlObjectModification();
    modification.setAction(action);
    modification.setFieldName(fieldName);
    return modification;
  }

  @Test
  void creatingTheFieldOfASignatureInTheDocumentIsAnotherSignature() {
    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(modification(PdfObjectModificationType.CREATION, "Signature3")),
                Set.of("Signature1", "Signature3")))
        .containsExactly(LaterChange.OTHER_SIGNATURES);
  }

  @Test
  void newObjectsWithoutAFieldGoWithTheNewSignature() {
    Set<String> signatures = Set.of("Signature1", "Signature3");

    // Una firma visible agrega además el perfil de color del sello en el catálogo.
    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(
                    modification(PdfObjectModificationType.CREATION, "Signature3"),
                    modification(PdfObjectModificationType.CREATION, null)),
                signatures))
        .containsExactly(LaterChange.OTHER_SIGNATURES);
    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(modification(PdfObjectModificationType.CREATION, null)), signatures))
        .containsExactly(LaterChange.FORM_FILL);
  }

  @Test
  void anyOtherChangeOfFieldsIsFillingTheForm() {
    Set<String> signatures = Set.of("Signature1");

    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(modification(PdfObjectModificationType.MODIFICATION, null)), signatures))
        .containsExactly(LaterChange.FORM_FILL);
    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(modification(PdfObjectModificationType.CREATION, "monto")), signatures))
        .containsExactly(LaterChange.FORM_FILL);
    // Cambiar el campo de una firma existente no es cofirmar.
    assertThat(
            SignatureDetailsMapper.signatureOrFormFill(
                List.of(modification(PdfObjectModificationType.MODIFICATION, "Signature1")),
                signatures))
        .containsExactly(LaterChange.FORM_FILL);
  }

  @Test
  void onlyFilledFieldsWithoutAVisualDifferenceNeedTheFullComparison() {
    assertThat(DssSignatureValidator.needsFullVisualComparison(report(LaterChange.FORM_FILL)))
        .isTrue();
    assertThat(
            DssSignatureValidator.needsFullVisualComparison(
                report(LaterChange.FORM_FILL, LaterChange.VISUAL_DIFFERENCE)))
        .isFalse();
    assertThat(
            DssSignatureValidator.needsFullVisualComparison(report(LaterChange.OTHER_SIGNATURES)))
        .isFalse();
    assertThat(DssSignatureValidator.needsFullVisualComparison(report())).isFalse();
  }

  @Test
  void aDocumentTooLongToCompareIsMarkedInsteadOfPassingSilently() {
    // SEC-A4: más allá del tope no se compara, pero se advierte en la firma con campos llenados.
    ValidationReport marked =
        DssSignatureValidator.notVisuallyCompared(report(LaterChange.FORM_FILL));
    ValidationReport untouched =
        DssSignatureValidator.notVisuallyCompared(report(LaterChange.OTHER_SIGNATURES));

    assertThat(marked.signatures().getFirst().details().orElseThrow().laterChanges())
        .contains(LaterChange.FORM_FILL, LaterChange.NOT_VISUALLY_COMPARED);
    assertThat(marked.signatures().getFirst().details().orElseThrow().hasSuspiciousChanges())
        .isTrue();
    assertThat(untouched.signatures().getFirst().details().orElseThrow().laterChanges())
        .containsExactly(LaterChange.OTHER_SIGNATURES);
  }

  private static ValidationReport report(LaterChange... changes) {
    EnumSet<LaterChange> set = EnumSet.noneOf(LaterChange.class);
    set.addAll(List.of(changes));
    SignatureDetails details =
        new SignatureDetails(
            List.of(),
            true,
            true,
            true,
            RevocationInfo.unknown(),
            List.of(),
            set,
            List.of(),
            List.of());
    return new ValidationReport(
        List.of(
            new SignatureCheck(
                "S-1",
                "PERSONA",
                Indication.TOTAL_PASSED,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(details))));
  }
}
