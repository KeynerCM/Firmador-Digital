package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Texts.tr;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureExtender;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.List;
import java.util.Objects;

/**
 * Amplía a PAdES-BASELINE-LTA las firmas de un documento que no tienen validez a largo plazo
 * (RF-09), por ejemplo las hechas sin sello de tiempo, que GAUDI marca «sin garantía de validez en
 * el tiempo».
 *
 * <p>Igual que al firmar (ADR 0003), el resultado se valida antes de entregarlo: si alguna firma no
 * queda válida a largo plazo, se descarta y se informa el motivo.
 */
public final class ExtendToLongTermUseCase {

  private final SignatureExtender extender;
  private final SignatureValidator validator;

  /**
   * Crea el caso de uso.
   *
   * @param extender puerto que amplía las firmas
   * @param validator puerto que valida antes y después
   */
  public ExtendToLongTermUseCase(SignatureExtender extender, SignatureValidator validator) {
    this.extender = Objects.requireNonNull(extender, "extender");
    this.validator = Objects.requireNonNull(validator, "validator");
  }

  /**
   * Indica si conviene ampliar el documento: tiene firmas, ninguna es inválida ni tiene cambios
   * sospechosos después, y alguna no es válida a largo plazo.
   *
   * @param report validación del documento
   * @return {@code true} si la ampliación tiene sentido
   */
  public static boolean canExtend(ValidationReport report) {
    List<SignatureCheck> signatures = report.signatures();
    return !signatures.isEmpty()
        && signatures.stream().noneMatch(check -> check.indication() == Indication.TOTAL_FAILED)
        && signatures.stream().noneMatch(ExtendToLongTermUseCase::hasSuspiciousChanges)
        && !signatures.stream().allMatch(SignatureCheck::isValidLongTerm);
  }

  /**
   * Amplía las firmas del documento.
   *
   * @param document documento firmado
   * @return documento con todas sus firmas válidas a largo plazo, verificado
   * @throws SigningException si no hay nada que ampliar, alguna firma es inválida o el resultado no
   *     alcanza el nivel exigido
   */
  public PdfDocument extend(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    ValidationReport before = validator.validate(document);
    if (before.signatures().isEmpty()) {
      throw new SigningException(tr("El documento no tiene firmas que ampliar."));
    }
    for (SignatureCheck check : before.signatures()) {
      if (check.indication() == Indication.TOTAL_FAILED) {
        throw new SigningException(
            tr(
                "La firma de %s no es válida%s; no se puede ampliar una firma inválida.",
                check.signerName(), check.subIndication().map(sub -> " (" + sub + ")").orElse("")));
      }
    }
    for (SignatureCheck check : before.signatures()) {
      if (hasSuspiciousChanges(check)) {
        throw new SigningException(
            tr(
                "El documento tuvo cambios sospechosos después de la firma de %s; no se amplía para"
                    + " no darle validez a largo plazo. Revise el detalle en Validar.",
                check.signerName()));
      }
    }
    if (before.signatures().stream().allMatch(SignatureCheck::isValidLongTerm)) {
      throw new SigningException(
          tr("Todas las firmas ya son válidas a largo plazo; no hace falta ampliarlas."));
    }

    PdfDocument extended = extender.extend(document, SignatureLevel.MINIMUM_ACCEPTED);
    ValidationReport after = validator.validate(extended);
    requireAllLongTerm(before, after);
    return extended;
  }

  private static boolean hasSuspiciousChanges(SignatureCheck check) {
    return check.details().map(SignatureDetails::hasSuspiciousChanges).orElse(false);
  }

  private static void requireAllLongTerm(ValidationReport before, ValidationReport after) {
    // Exactamente las mismas: ampliar agrega sellos de tiempo, nunca firmas.
    if (!after.signatureIds().equals(before.signatureIds())) {
      throw new SigningException(
          tr(
              "Las firmas del documento ampliado no coinciden con las originales. El documento"
                  + " no se guardó."));
    }
    for (SignatureCheck check : after.signatures()) {
      if (hasSuspiciousChanges(check)) {
        throw new SigningException(
            tr(
                "La ampliación dejó cambios sospechosos después de la firma de %s. El documento no"
                    + " se guardó.",
                check.signerName()));
      }
      if (!check.isValidLongTerm()) {
        throw new SigningException(
            tr(
                "La firma de %s no alcanzó el nivel PAdES-BASELINE-LTA (nivel: %s, resultado:"
                    + " %s%s). El documento no se guardó.",
                check.signerName(),
                check.level().map(Enum::name).orElse(tr("desconocido")),
                check.indication(),
                check.subIndication().map(sub -> " / " + sub).orElse("")));
      }
    }
  }
}
